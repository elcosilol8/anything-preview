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

/** Dart language definition for the expansion parser catalog. */
public val dartSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "dart",
        displayName = "Dart",
        extensions = listOf(
            "dart",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-dart",
        ),
        aliases = listOf(
            "dart",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "abstract",
            "as",
            "assert",
            "async",
            "await",
            "break",
            "case",
            "catch",
            "class",
            "const",
            "continue",
            "covariant",
            "default",
            "deferred",
            "do",
            "dynamic",
            "else",
            "enum",
            "export",
            "extends",
            "extension",
            "external",
            "factory",
            "false",
            "final",
            "finally",
            "for",
            "get",
            "hide",
            "if",
            "implements",
            "import",
            "in",
            "interface",
            "is",
            "late",
            "library",
            "mixin",
            "new",
            "null",
            "of",
            "on",
            "operator",
            "part",
            "required",
            "rethrow",
            "return",
            "sealed",
            "set",
            "show",
            "static",
            "super",
            "switch",
            "sync",
            "this",
            "throw",
            "true",
            "try",
            "type",
            "typedef",
            "var",
            "void",
            "while",
            "with",
            "yield",
        ),
        typeNames = setOf(
            "int",
            "double",
            "num",
            "bool",
            "String",
            "List",
            "Map",
            "Set",
            "Future",
            "Stream",
            "Iterable",
            "Object",
            "Record",
        ),
        builtins = setOf(
            "print",
            "identical",
            "hashCode",
            "toString",
            "map",
            "where",
            "fold",
            "reduce",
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
                regex = "\\bclass\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Dart class declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bString\\s+([a-z_][A-Za-z0-9_]*)\\s*\\(",
                nameGroup = 1,
                description = "Dart function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bfinal\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Dart variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Dart constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Dart import",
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
                title = "Dart function",
                body = listOf(
                    "String \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Dart function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Dart conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "Dart if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Dart loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "Dart for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Dart class",
                body = listOf(
                    "class \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Dart class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "dart-debug-output",
                regex = "\\bprint\\b",
                message = "Debug output via print should not ship in Dart",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "dart-forbidden",
                regex = "dynamic",
                message = "'dynamic' is discouraged in Dart",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "dart-dynamic",
                regex = "\\bdynamic\\b",
                message = "dynamic disables static checking",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "dart-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "Dart type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "dart-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in Dart; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "dart-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Dart",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "class Greeter {",
            "  final String name;",
            "  Greeter(this.name);",
            "  String greet() {",
            "    return 'Hello \u0024name';",
            "  }",
            "}",
        ),
        debugPrintToken = "print",
        forbiddenTokens = listOf(
            "dynamic",
        ),
    ),
)

/** Grammar sketch for Dart: declarations, statements and expressions. */
public fun dartGrammar(): Grammar = grammar("dart", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'class'", "Identifier", "Block")
        alt("'String'", "Identifier", "Group", "Block")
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

/** Lua language definition for the expansion parser catalog. */
public val luaSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "lua",
        displayName = "Lua",
        extensions = listOf(
            "lua",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-lua",
        ),
        aliases = listOf(
            "lua",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "and",
            "break",
            "do",
            "else",
            "elseif",
            "end",
            "false",
            "for",
            "function",
            "goto",
            "if",
            "in",
            "local",
            "nil",
            "not",
            "or",
            "repeat",
            "return",
            "then",
            "true",
            "until",
            "while",
        ),
        typeNames = setOf(
            "string",
            "number",
            "boolean",
            "table",
            "userdata",
            "thread",
            "integer",
        ),
        builtins = setOf(
            "print",
            "pairs",
            "ipairs",
            "tostring",
            "tonumber",
            "type",
            "setmetatable",
            "getmetatable",
            "pcall",
            "require",
            "select",
            "rawget",
            "rawset",
        ),
        operators = listOf(
            "==",
            "~=",
            "<=",
            ">=",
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
            "^",
            "#",
            "&",
            "|",
            "~",
            "<<",
            ">>",
            "//",
        ),
        lineComments = listOf(
            "--",
        ),
        blockComments = listOf(
            BlockCommentSpec(
                start = "--[[",
                end = "]]",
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
                regex = "^local\\s+([A-Z][A-Za-z0-9_]*)\\s*=",
                nameGroup = 1,
                description = "Lua table declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bfunction\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Lua function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\blocal\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Lua variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Lua constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Lua import",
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
                title = "Lua function",
                body = listOf(
                    "function \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Lua function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Lua conditional",
                body = listOf(
                    "if \u00241",
                    "  \u00242",
                    "else",
                    "  \u00240",
                    "end",
                ),
                description = "Lua if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Lua loop",
                body = listOf(
                    "for \u00241 in \u00242",
                    "  \u00240",
                    "end",
                ),
                description = "Lua for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Lua class",
                body = listOf(
                    "local \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Lua class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "lua-debug-output",
                regex = "\\bprint\\b",
                message = "Debug output via print should not ship in Lua",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "lua-forbidden",
                regex = "goto",
                message = "'goto' is discouraged in Lua",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "lua-global-assign",
                regex = "^[A-Za-z_]+\\s*=",
                message = "Assignment without local creates a global",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "lua-type-name-case",
                regex = "\\blocal\\s+[a-z]",
                message = "Lua type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "lua-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Lua source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "lua-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Lua",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "local Greeter = {}",
            "function Greeter.greet(name)",
            "  local message = \"Hello\"",
            "  return message .. name",
            "end",
        ),
        debugPrintToken = "print",
        forbiddenTokens = listOf(
            "goto",
        ),
    ),
)

/** Grammar sketch for Lua: declarations, statements and expressions. */
public fun luaGrammar(): Grammar = grammar("lua", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'local'", "Identifier", "Block")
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

/** Perl language definition for the expansion parser catalog. */
public val perlSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "perl",
        displayName = "Perl",
        extensions = listOf(
            "pl",
            "pm",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-perl",
        ),
        aliases = listOf(
            "perl",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "my",
            "our",
            "local",
            "sub",
            "package",
            "use",
            "return",
            "if",
            "elsif",
            "else",
            "unless",
            "while",
            "until",
            "for",
            "foreach",
            "next",
            "last",
            "redo",
            "goto",
            "die",
            "warn",
            "print",
            "say",
            "given",
            "when",
            "default",
            "state",
            "feature",
            "require",
            "BEGIN",
            "END",
        ),
        typeNames = setOf(
            "scalar",
            "array",
            "hash",
            "code",
            "ref",
            "glob",
        ),
        builtins = setOf(
            "push",
            "pop",
            "shift",
            "unshift",
            "split",
            "join",
            "map",
            "grep",
            "sort",
            "keys",
            "values",
            "chomp",
        ),
        operators = listOf(
            "==",
            "!=",
            "<=",
            ">=",
            "=~",
            "!~",
            "<=>",
            "eq",
            "ne",
            "lt",
            "gt",
            "le",
            "ge",
            "cmp",
            ".",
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
        ),
        lineComments = listOf(
            "#",
        ),
        blockComments = listOf(
            BlockCommentSpec(
                start = "=pod",
                end = "=cut",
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
                kind = SymbolKind.MODULE,
                regex = "\\bpackage\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Perl package declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bsub\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Perl function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bmy\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Perl variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Perl constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Perl import",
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
                title = "Perl function",
                body = listOf(
                    "sub \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Perl function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Perl conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "Perl if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Perl loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "Perl for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Perl class",
                body = listOf(
                    "package \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Perl class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "perl-debug-output",
                regex = "\\bprint\\b",
                message = "Debug output via print should not ship in Perl",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "perl-forbidden",
                regex = "eval",
                message = "'eval' is discouraged in Perl",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "perl-no-strict",
                regex = "use strict",
                message = "Enable strictures in Perl modules",
                severity = Severity.WARNING,
                negated = true,
            ),
            LanguageDiagnosticRule(
                id = "perl-type-name-case",
                regex = "\\bpackage\\s+[a-z]",
                message = "Perl type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "perl-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in Perl; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "perl-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Perl",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "package Greeter;",
            "use strict;",
            "sub greet {",
            "    my (\u0024name) = @_;",
            "    return \"Hello \" . \u0024name;",
            "}",
            "1;",
        ),
        debugPrintToken = "print",
        forbiddenTokens = listOf(
            "eval",
        ),
    ),
)

/** Grammar sketch for Perl: declarations, statements and expressions. */
public fun perlGrammar(): Grammar = grammar("perl", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'package'", "Identifier", "Block")
        alt("'sub'", "Identifier", "Group", "Block")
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

/** R language definition for the expansion parser catalog. */
public val rSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "r",
        displayName = "R",
        extensions = listOf(
            "r",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-r",
        ),
        aliases = listOf(
            "r",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "if",
            "else",
            "repeat",
            "while",
            "function",
            "for",
            "in",
            "next",
            "break",
            "TRUE",
            "FALSE",
            "NULL",
            "Inf",
            "NaN",
            "NA",
            "NA_integer_",
            "NA_real_",
            "NA_character_",
        ),
        typeNames = setOf(
            "numeric",
            "integer",
            "character",
            "logical",
            "complex",
            "raw",
            "factor",
            "data.frame",
            "matrix",
            "list",
            "vector",
        ),
        builtins = setOf(
            "print",
            "cat",
            "length",
            "names",
            "sapply",
            "lapply",
            "apply",
            "paste",
            "paste0",
            "library",
            "require",
            "read.csv",
        ),
        operators = listOf(
            "==",
            "!=",
            "<=",
            ">=",
            "<-",
            "->",
            "<<-",
            "->>",
            "%>%",
            "=",
            "<",
            ">",
            "+",
            "-",
            "*",
            "/",
            "%",
            "^",
            "&",
            "|",
            "!",
            "~",
            ":",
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
                kind = SymbolKind.FUNCTION,
                regex = "^([a-z_][A-Za-z0-9_]*)\\s*<-\\s*function",
                nameGroup = 1,
                description = "R function assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bfunction\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "R function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bmessage\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "R variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "R constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "R import",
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
                title = "R function",
                body = listOf(
                    "function \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a R function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "R conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "R if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "R loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "R for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "R class",
                body = listOf(
                    "greeter \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a R class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "r-debug-output",
                regex = "\\bprint\\b",
                message = "Debug output via print should not ship in R",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "r-forbidden",
                regex = "attach",
                message = "'attach' is discouraged in R",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "r-attach",
                regex = "\\battach\\s*\\(",
                message = "attach masks variables; use explicit data frames",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "r-type-name-case",
                regex = "\\bgreeter\\s+[a-z]",
                message = "R type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "r-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in R; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "r-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in R",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "greeter <- function(name) {",
            "  message <- \"Hello\"",
            "  paste(message, name)",
            "}",
            "result <- greeter(\"Ada\")",
        ),
        debugPrintToken = "print",
        forbiddenTokens = listOf(
            "attach",
        ),
    ),
)

/** Grammar sketch for R: declarations, statements and expressions. */
public fun rGrammar(): Grammar = grammar("r", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'greeter'", "Identifier", "Block")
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
