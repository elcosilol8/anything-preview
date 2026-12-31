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

/** C language definition for the expansion parser catalog. */
public val cSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "c",
        displayName = "C",
        extensions = listOf(
            "c",
            "h",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-c",
        ),
        aliases = listOf(
            "c",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "auto",
            "break",
            "case",
            "char",
            "const",
            "continue",
            "default",
            "do",
            "double",
            "else",
            "enum",
            "extern",
            "float",
            "for",
            "goto",
            "if",
            "inline",
            "int",
            "long",
            "register",
            "restrict",
            "return",
            "short",
            "signed",
            "sizeof",
            "static",
            "struct",
            "switch",
            "typedef",
            "union",
            "unsigned",
            "void",
            "volatile",
            "while",
            "_Bool",
            "_Complex",
            "_Generic",
        ),
        typeNames = setOf(
            "size_t",
            "ptrdiff_t",
            "int8_t",
            "int16_t",
            "int32_t",
            "int64_t",
            "uint8_t",
            "uint32_t",
            "uint64_t",
            "FILE",
            "bool",
            "va_list",
        ),
        builtins = setOf(
            "printf",
            "fprintf",
            "malloc",
            "calloc",
            "realloc",
            "free",
            "memcpy",
            "memset",
            "strlen",
            "strcpy",
            "strcmp",
            "exit",
            "abort",
            "assert",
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
            "&=",
            "|=",
            "^=",
            "<<=",
            ">>=",
            "->",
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
                regex = "\\bstruct\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "C struct declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bint\\s+([a-z_][A-Za-z0-9_]*)\\s*\\(",
                nameGroup = 1,
                description = "C function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bint\\s+([a-z_][A-Za-z0-9_]*)\\s*[=;:]",
                nameGroup = 1,
                description = "C variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "C constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "C import",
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
        preprocessorPrefix = "#",
    ),
    assistance = AssistanceSpec(
        snippets = listOf(
            SnippetSpec(
                trigger = "fn",
                title = "C function",
                body = listOf(
                    "int \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a C function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "C conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "C if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "C loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "C for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "C class",
                body = listOf(
                    "struct \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a C class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "c-debug-output",
                regex = "\\bprintf\\b",
                message = "Debug output via printf should not ship in C",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "c-forbidden",
                regex = "goto",
                message = "'goto' is discouraged in C",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "c-unsafe-strcpy",
                regex = "\\bstrcpy\\s*\\(",
                message = "strcpy can overflow; use a bounded copy",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "c-type-name-case",
                regex = "\\bstruct\\s+[a-z]",
                message = "C type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "c-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in C; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "c-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in C",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "#include <stdio.h>",
            "struct Greeter {",
            "    const char *name;",
            "};",
            "int greet(void) {",
            "    printf(\"Hello\\n\");",
            "    return 0;",
            "}",
        ),
        debugPrintToken = "printf",
        forbiddenTokens = listOf(
            "goto",
        ),
    ),
)

/** Grammar sketch for C: declarations, statements and expressions. */
public fun cGrammar(): Grammar = grammar("c", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'struct'", "Identifier", "Block")
        alt("'int'", "Identifier", "Group", "Block")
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

/** C++ language definition for the expansion parser catalog. */
public val cppSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "cpp",
        displayName = "C++",
        extensions = listOf(
            "cpp",
            "cxx",
            "cc",
            "hpp",
            "hh",
            "hxx",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-cpp",
        ),
        aliases = listOf(
            "cpp",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "class",
            "struct",
            "union",
            "enum",
            "namespace",
            "template",
            "typename",
            "public",
            "private",
            "protected",
            "virtual",
            "override",
            "final",
            "friend",
            "inline",
            "constexpr",
            "consteval",
            "constinit",
            "static",
            "extern",
            "mutable",
            "volatile",
            "noexcept",
            "nullptr",
            "true",
            "false",
            "if",
            "else",
            "for",
            "while",
            "do",
            "switch",
            "case",
            "break",
            "continue",
            "return",
            "new",
            "delete",
            "this",
            "throw",
            "try",
            "catch",
            "sizeof",
            "concept",
            "requires",
            "co_await",
            "co_yield",
            "co_return",
            "using",
            "typedef",
            "auto",
            "void",
            "int",
            "long",
            "double",
            "float",
            "bool",
            "char",
            "unsigned",
            "signed",
        ),
        typeNames = setOf(
            "string",
            "vector",
            "map",
            "unordered_map",
            "set",
            "optional",
            "variant",
            "unique_ptr",
            "shared_ptr",
            "weak_ptr",
            "pair",
            "tuple",
            "size_t",
            "int32_t",
            "uint64_t",
        ),
        builtins = setOf(
            "cout",
            "cin",
            "endl",
            "move",
            "forward",
            "make_unique",
            "make_shared",
            "sort",
            "find",
            "transform",
            "accumulate",
            "printf",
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
            "&=",
            "|=",
            "^=",
            "<<=",
            ">>=",
            "->",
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
            ".",
            "::",
            ".*",
            "->*",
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
                description = "C++ class declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bstd::string\\s+([a-z_][A-Za-z0-9_]*)\\s*\\(",
                nameGroup = 1,
                description = "C++ function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bauto\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "C++ variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "C++ constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "C++ import",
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
        preprocessorPrefix = "#",
    ),
    assistance = AssistanceSpec(
        snippets = listOf(
            SnippetSpec(
                trigger = "fn",
                title = "C++ function",
                body = listOf(
                    "std::string \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a C++ function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "C++ conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "C++ if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "C++ loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "C++ for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "C++ class",
                body = listOf(
                    "class \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a C++ class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "cpp-debug-output",
                regex = "\\bcout\\b",
                message = "Debug output via cout should not ship in C++",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "cpp-forbidden",
                regex = "goto",
                message = "'goto' is discouraged in C++",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "cpp-raw-new",
                regex = "\\bnew\\s+\\w+",
                message = "Prefer smart pointers over raw new",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "cpp-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "C++ type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "cpp-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in C++; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "cpp-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in C++",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "#include <string>",
            "class Greeter {",
            "public:",
            "    std::string greet() const {",
            "        return \"Hello\";",
            "    }",
            "};",
        ),
        debugPrintToken = "cout",
        forbiddenTokens = listOf(
            "goto",
        ),
    ),
)

/** Grammar sketch for C++: declarations, statements and expressions. */
public fun cppGrammar(): Grammar = grammar("cpp", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'class'", "Identifier", "Block")
        alt("'std::string'", "Identifier", "Group", "Block")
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

/** C# language definition for the expansion parser catalog. */
public val csharpSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "csharp",
        displayName = "C#",
        extensions = listOf(
            "cs",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-csharp",
        ),
        aliases = listOf(
            "csharp",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "class",
            "struct",
            "interface",
            "enum",
            "record",
            "namespace",
            "using",
            "public",
            "private",
            "protected",
            "internal",
            "static",
            "final",
            "abstract",
            "virtual",
            "override",
            "sealed",
            "readonly",
            "const",
            "void",
            "int",
            "long",
            "double",
            "float",
            "bool",
            "char",
            "string",
            "var",
            "dynamic",
            "object",
            "if",
            "else",
            "for",
            "foreach",
            "while",
            "do",
            "switch",
            "case",
            "break",
            "continue",
            "return",
            "new",
            "this",
            "base",
            "try",
            "catch",
            "finally",
            "throw",
            "lock",
            "async",
            "await",
            "yield",
            "out",
            "ref",
            "in",
            "params",
            "is",
            "as",
            "typeof",
            "nameof",
        ),
        typeNames = setOf(
            "String",
            "Int32",
            "Int64",
            "Double",
            "Boolean",
            "Object",
            "List",
            "Dictionary",
            "HashSet",
            "Task",
            "IEnumerable",
            "StringBuilder",
            "DateTime",
            "Guid",
        ),
        builtins = setOf(
            "Console",
            "WriteLine",
            "Math",
            "Convert",
            "Enumerable",
            "ToList",
            "Where",
            "Select",
            "FirstOrDefault",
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
                prefixes = listOf(
                    "\u0024",
                    "@",
                ),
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
                description = "C# class declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bstring\\s+([a-z_][A-Za-z0-9_]*)\\s*\\(",
                nameGroup = 1,
                description = "C# function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bvar\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "C# variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "C# constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "C# import",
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
                title = "C# function",
                body = listOf(
                    "string \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a C# function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "C# conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "C# if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "C# loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "C# for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "C# class",
                body = listOf(
                    "class \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a C# class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "csharp-debug-output",
                regex = "\\bWriteLine\\b",
                message = "Debug output via WriteLine should not ship in C#",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "csharp-forbidden",
                regex = "goto",
                message = "'goto' is discouraged in C#",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "csharp-async-void",
                regex = "async\\s+void",
                message = "async void hides exceptions; return Task",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "csharp-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "C# type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "csharp-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in C#; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "csharp-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in C#",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "using System;",
            "public class Greeter {",
            "    public string Greet() {",
            "        var message = \"Hello\";",
            "        return message;",
            "    }",
            "}",
        ),
        debugPrintToken = "WriteLine",
        forbiddenTokens = listOf(
            "goto",
        ),
    ),
)

/** Grammar sketch for C#: declarations, statements and expressions. */
public fun csharpGrammar(): Grammar = grammar("csharp", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'class'", "Identifier", "Block")
        alt("'string'", "Identifier", "Group", "Block")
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

/** Go language definition for the expansion parser catalog. */
public val goSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "go",
        displayName = "Go",
        extensions = listOf(
            "go",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-go",
        ),
        aliases = listOf(
            "go",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "break",
            "case",
            "chan",
            "const",
            "continue",
            "default",
            "defer",
            "else",
            "fallthrough",
            "for",
            "func",
            "go",
            "goto",
            "if",
            "import",
            "interface",
            "map",
            "package",
            "range",
            "return",
            "select",
            "struct",
            "switch",
            "type",
            "var",
        ),
        typeNames = setOf(
            "int",
            "int8",
            "int16",
            "int32",
            "int64",
            "uint",
            "uint32",
            "uint64",
            "float32",
            "float64",
            "bool",
            "string",
            "byte",
            "rune",
            "error",
            "any",
        ),
        builtins = setOf(
            "append",
            "cap",
            "close",
            "complex",
            "copy",
            "delete",
            "imag",
            "len",
            "make",
            "new",
            "panic",
            "print",
            "println",
            "real",
            "recover",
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
            "<-",
            ":=",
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
                regex = "\\btype\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Go type declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bfunc\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Go function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bvar\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Go variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Go constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Go import",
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
                title = "Go function",
                body = listOf(
                    "func \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Go function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Go conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "Go if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Go loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "Go for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Go class",
                body = listOf(
                    "type \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Go class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "go-debug-output",
                regex = "\\bprintln\\b",
                message = "Debug output via println should not ship in Go",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "go-forbidden",
                regex = "goto",
                message = "'goto' is discouraged in Go",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "go-ignored-error",
                regex = "_\\s*=\\s*\\w+\\(",
                message = "Ignored error return value",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "go-type-name-case",
                regex = "\\btype\\s+[a-z]",
                message = "Go type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "go-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in Go; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "go-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Go",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "package main",
            "type Greeter struct {",
            "    Name string",
            "}",
            "func (g Greeter) Greet() string {",
            "    return \"Hello \" + g.Name",
            "}",
        ),
        debugPrintToken = "println",
        forbiddenTokens = listOf(
            "goto",
        ),
    ),
)

/** Grammar sketch for Go: declarations, statements and expressions. */
public fun goGrammar(): Grammar = grammar("go", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'type'", "Identifier", "Block")
        alt("'func'", "Identifier", "Group", "Block")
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
