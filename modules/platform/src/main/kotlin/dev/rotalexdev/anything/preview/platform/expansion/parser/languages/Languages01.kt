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

/** Kotlin language definition for the expansion parser catalog. */
public val kotlinSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "kotlin",
        displayName = "Kotlin",
        extensions = listOf(
            "kt",
            "kts",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-kotlin",
        ),
        aliases = listOf(
            "kotlin",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "fun",
            "val",
            "var",
            "class",
            "object",
            "interface",
            "companion",
            "init",
            "constructor",
            "by",
            "lazy",
            "lateinit",
            "override",
            "open",
            "final",
            "abstract",
            "sealed",
            "data",
            "enum",
            "inner",
            "out",
            "in",
            "is",
            "as",
            "if",
            "else",
            "when",
            "for",
            "while",
            "do",
            "return",
            "break",
            "continue",
            "try",
            "catch",
            "finally",
            "throw",
            "import",
            "package",
            "private",
            "protected",
            "public",
            "internal",
            "suspend",
            "inline",
            "noinline",
            "crossinline",
            "reified",
            "operator",
            "infix",
            "tailrec",
            "external",
            "actual",
            "expect",
            "typealias",
            "where",
            "this",
            "super",
            "null",
            "true",
            "false",
        ),
        typeNames = setOf(
            "Int",
            "Long",
            "Double",
            "Float",
            "Boolean",
            "Char",
            "String",
            "Byte",
            "Short",
            "Unit",
            "Any",
            "Nothing",
            "List",
            "Map",
            "Set",
            "Array",
            "Pair",
            "Triple",
            "Result",
            "Sequence",
        ),
        builtins = setOf(
            "println",
            "print",
            "listOf",
            "mapOf",
            "setOf",
            "arrayOf",
            "require",
            "check",
            "error",
            "TODO",
            "run",
            "let",
            "apply",
            "also",
            "with",
            "repeat",
            "rangeTo",
            "until",
            "downTo",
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
                quote = "\"\"\"",
                multiline = true,
                escapes = false,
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
                description = "Kotlin class declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bfun\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Kotlin function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bval\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Kotlin variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Kotlin constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Kotlin import",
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
                title = "Kotlin function",
                body = listOf(
                    "fun \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Kotlin function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Kotlin conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "Kotlin if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Kotlin loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "Kotlin for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Kotlin class",
                body = listOf(
                    "class \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Kotlin class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "kotlin-debug-output",
                regex = "\\bprintln\\b",
                message = "Debug output via println should not ship in Kotlin",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "kotlin-forbidden",
                regex = "!!",
                message = "'!!' is discouraged in Kotlin",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "kotlin-force-unwrap",
                regex = "!!",
                message = "Force unwrap can crash; prefer a null check",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "kotlin-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "Kotlin type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "kotlin-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in Kotlin; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "kotlin-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Kotlin",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "package demo",
            "class Greeter(val name: String) {",
            "    fun greet(): String {",
            "        val message = \"Hello\"",
            "        return message + name",
            "    }",
            "}",
        ),
        debugPrintToken = "println",
        forbiddenTokens = listOf(),
    ),
)

/** Grammar sketch for Kotlin: declarations, statements and expressions. */
public fun kotlinGrammar(): Grammar = grammar("kotlin", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'class'", "Identifier", "Block")
        alt("'fun'", "Identifier", "Group", "Block")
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

/** Java language definition for the expansion parser catalog. */
public val javaSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "java",
        displayName = "Java",
        extensions = listOf(
            "java",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-java",
        ),
        aliases = listOf(
            "java",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "class",
            "interface",
            "enum",
            "record",
            "extends",
            "implements",
            "public",
            "private",
            "protected",
            "static",
            "final",
            "abstract",
            "void",
            "int",
            "long",
            "double",
            "float",
            "boolean",
            "char",
            "byte",
            "short",
            "if",
            "else",
            "for",
            "while",
            "do",
            "switch",
            "case",
            "default",
            "break",
            "continue",
            "return",
            "new",
            "this",
            "super",
            "instanceof",
            "try",
            "catch",
            "finally",
            "throw",
            "throws",
            "import",
            "package",
            "var",
            "yield",
            "sealed",
            "permits",
            "synchronized",
            "volatile",
            "transient",
            "native",
            "strictfp",
            "assert",
            "goto",
            "const",
        ),
        typeNames = setOf(
            "String",
            "Integer",
            "Long",
            "Double",
            "Boolean",
            "Object",
            "List",
            "Map",
            "Set",
            "Optional",
            "Stream",
            "StringBuilder",
            "Exception",
            "RuntimeException",
        ),
        builtins = setOf(
            "System",
            "Math",
            "Objects",
            "Arrays",
            "Collections",
            "println",
            "printf",
            "equals",
            "hashCode",
            "toString",
            "valueOf",
            "parseInt",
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
                description = "Java class declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bString\\s+([a-z_][A-Za-z0-9_]*)\\s*\\(",
                nameGroup = 1,
                description = "Java function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bString\\s+([a-z_][A-Za-z0-9_]*)\\s*[=;:]",
                nameGroup = 1,
                description = "Java variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Java constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Java import",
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
                title = "Java function",
                body = listOf(
                    "String \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Java function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Java conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "Java if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Java loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "Java for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Java class",
                body = listOf(
                    "class \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Java class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "java-debug-output",
                regex = "\\bprintln\\b",
                message = "Debug output via println should not ship in Java",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "java-forbidden",
                regex = "goto",
                message = "'goto' is discouraged in Java",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "java-raw-type",
                regex = "\\bList\\s+\\w+\\s*=",
                message = "Raw List type; add a type parameter",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "java-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "Java type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "java-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in Java; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "java-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Java",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "package demo;",
            "public class Greeter {",
            "    private final String name;",
            "    public String greet() {",
            "        return \"Hello \" + name;",
            "    }",
            "}",
        ),
        debugPrintToken = "println",
        forbiddenTokens = listOf(
            "goto",
        ),
    ),
)

/** Grammar sketch for Java: declarations, statements and expressions. */
public fun javaGrammar(): Grammar = grammar("java", "Program") {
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

/** Scala language definition for the expansion parser catalog. */
public val scalaSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "scala",
        displayName = "Scala",
        extensions = listOf(
            "scala",
            "sc",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-scala",
        ),
        aliases = listOf(
            "scala",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "class",
            "object",
            "trait",
            "extends",
            "with",
            "type",
            "private",
            "protected",
            "override",
            "final",
            "sealed",
            "abstract",
            "implicit",
            "lazy",
            "val",
            "var",
            "def",
            "if",
            "else",
            "for",
            "while",
            "do",
            "match",
            "case",
            "yield",
            "return",
            "throw",
            "try",
            "catch",
            "finally",
            "new",
            "this",
            "super",
            "import",
            "package",
            "given",
            "using",
            "enum",
            "export",
            "extension",
            "inline",
            "opaque",
            "transparent",
        ),
        typeNames = setOf(
            "Int",
            "Long",
            "Double",
            "Boolean",
            "String",
            "Unit",
            "Any",
            "AnyRef",
            "List",
            "Map",
            "Set",
            "Option",
            "Either",
            "Future",
            "Seq",
            "Vector",
        ),
        builtins = setOf(
            "println",
            "Some",
            "None",
            "Right",
            "Left",
            "require",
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
                description = "Scala class declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bdef\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Scala function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bval\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Scala variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Scala constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Scala import",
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
                title = "Scala function",
                body = listOf(
                    "def \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Scala function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Scala conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "Scala if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Scala loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "Scala for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Scala class",
                body = listOf(
                    "class \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Scala class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "scala-debug-output",
                regex = "\\bprintln\\b",
                message = "Debug output via println should not ship in Scala",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "scala-forbidden",
                regex = "return",
                message = "'return' is discouraged in Scala",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "scala-null",
                regex = "\\bnull\\b",
                message = "Avoid null in Scala; use Option",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "scala-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "Scala type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "scala-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in Scala; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "scala-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Scala",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "package demo",
            "class Greeter(name: String) {",
            "  def greet(): String = {",
            "    val message = \"Hello\"",
            "    message + name",
            "  }",
            "}",
        ),
        debugPrintToken = "println",
        forbiddenTokens = listOf(
            "return",
        ),
    ),
)

/** Grammar sketch for Scala: declarations, statements and expressions. */
public fun scalaGrammar(): Grammar = grammar("scala", "Program") {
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

/** Groovy language definition for the expansion parser catalog. */
public val groovySpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "groovy",
        displayName = "Groovy",
        extensions = listOf(
            "groovy",
            "gradle",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-groovy",
        ),
        aliases = listOf(
            "groovy",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "class",
            "interface",
            "trait",
            "extends",
            "implements",
            "public",
            "private",
            "protected",
            "static",
            "final",
            "abstract",
            "def",
            "void",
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
            "this",
            "super",
            "try",
            "catch",
            "finally",
            "throw",
            "throws",
            "import",
            "package",
            "in",
            "as",
            "instanceof",
            "assert",
            "enum",
        ),
        typeNames = setOf(
            "String",
            "Integer",
            "Long",
            "Double",
            "Boolean",
            "BigDecimal",
            "List",
            "Map",
            "Set",
            "Object",
            "Closure",
            "GString",
        ),
        builtins = setOf(
            "println",
            "print",
            "each",
            "collect",
            "findAll",
            "inject",
            "times",
            "upto",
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
                description = "Groovy class declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bString\\s+([a-z_][A-Za-z0-9_]*)\\s*\\(",
                nameGroup = 1,
                description = "Groovy function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bdef\\s+([a-z_][A-Za-z0-9_]*)\\s*[=;:]",
                nameGroup = 1,
                description = "Groovy variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Groovy constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Groovy import",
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
                title = "Groovy function",
                body = listOf(
                    "String \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Groovy function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Groovy conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "Groovy if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Groovy loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "Groovy for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Groovy class",
                body = listOf(
                    "class \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Groovy class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "groovy-debug-output",
                regex = "\\bprintln\\b",
                message = "Debug output via println should not ship in Groovy",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "groovy-forbidden",
                regex = "goto",
                message = "'goto' is discouraged in Groovy",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "groovy-eval",
                regex = "\\bevaluate\\s*\\(",
                message = "Dynamic evaluate is hard to audit",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "groovy-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "Groovy type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "groovy-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in Groovy; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "groovy-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Groovy",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "package demo",
            "class Greeter {",
            "    String name",
            "    String greet() {",
            "        return \"Hello \u0024{name}\"",
            "    }",
            "}",
        ),
        debugPrintToken = "println",
        forbiddenTokens = listOf(
            "goto",
        ),
    ),
)

/** Grammar sketch for Groovy: declarations, statements and expressions. */
public fun groovyGrammar(): Grammar = grammar("groovy", "Program") {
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
