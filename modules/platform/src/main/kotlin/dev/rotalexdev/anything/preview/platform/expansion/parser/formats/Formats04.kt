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

/** Makefile language definition for the expansion parser catalog. */
public val makefileSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "makefile",
        displayName = "Makefile",
        extensions = listOf(
            "mk",
            "mak",
        ),
        fileNames = listOf(
            "Makefile",
            "GNUmakefile",
        ),
        mimeTypes = listOf(
            "text/x-makefile",
        ),
        aliases = listOf(
            "makefile",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "all",
            "clean",
            "install",
            "test",
            "build",
            "check",
            "dist",
            "help",
            "phony",
            "suffixes",
            "precious",
            "intermediate",
            "secondary",
            "delete_on_error",
        ),
        typeNames = setOf(
            "string",
            "integer",
        ),
        builtins = setOf(
            "CC",
            "CXX",
            "CFLAGS",
            "CXXFLAGS",
            "LDFLAGS",
            "LDLIBS",
            "PREFIX",
            "DESTDIR",
            "SHELL",
            "MAKE",
        ),
        operators = listOf(
            ":=",
            "?=",
            "+=",
            "=",
            ":",
            "\u0024",
            "(",
            ")",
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
        blockStyle = BlockStyle.NONE,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.RULE,
                regex = "^([A-Za-z_][A-Za-z0-9_-]*)\\s*:",
                nameGroup = 1,
                description = "Make target",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "^([A-Z_][A-Z0-9_]*)\\s*=",
                nameGroup = 1,
                description = "Make variable",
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
                title = "Makefile section",
                body = listOf(
                    "\u00241",
                    "\u00240",
                ),
                description = "Insert a Makefile section",
            ),
            SnippetSpec(
                trigger = "entry",
                title = "Makefile entry",
                body = listOf(
                    "\u00241 = \u00242",
                    "\u00240",
                ),
                description = "Insert a Makefile entry",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "Makefile comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a Makefile comment",
            ),
            SnippetSpec(
                trigger = "block",
                title = "Makefile block",
                body = listOf(
                    "\u00241 {",
                    "  \u00240",
                    "}",
                ),
                description = "Insert a Makefile block",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "makefile-forbidden",
                regex = "rm\\ \\-rf\\ /",
                message = "'rm -rf /' is discouraged in Makefile",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "make-recursive-rm",
                regex = "rm\\s+-rf\\s+/",
                message = "Recursive delete from root is catastrophic",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "makefile-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Makefile source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "makefile-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Makefile",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "CC = cc",
            "CFLAGS = -O2 -Wall",
            "all: greeter",
            "greeter: main.o",
            "\t\u0024(CC) \u0024(CFLAGS) -o greeter main.o",
            "clean:",
            "\trm -f greeter main.o",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(),
    ),
)

/** Grammar sketch for Makefile: declarations, statements and expressions. */
public fun makefileGrammar(): Grammar = grammar("makefile", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("':'", "Identifier", "Block")
        alt("'='", "Identifier", "Group", "Block")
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

/** CMake language definition for the expansion parser catalog. */
public val cmakeSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "cmake",
        displayName = "CMake",
        extensions = listOf(
            "cmake",
        ),
        fileNames = listOf(
            "CMakeLists.txt",
        ),
        mimeTypes = listOf(
            "text/x-cmake",
        ),
        aliases = listOf(
            "cmake",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "cmake_minimum_required",
            "project",
            "add_executable",
            "add_library",
            "target_link_libraries",
            "target_include_directories",
            "target_compile_features",
            "find_package",
            "include",
            "set",
            "option",
            "if",
            "elseif",
            "else",
            "endif",
            "foreach",
            "endforeach",
            "while",
            "endwhile",
            "function",
            "endfunction",
            "macro",
            "endmacro",
            "message",
            "install",
            "enable_testing",
            "add_test",
        ),
        typeNames = setOf(
            "string",
            "boolean",
            "path",
            "filepath",
            "cache",
            "internal",
        ),
        builtins = setOf(
            "CMAKE_BUILD_TYPE",
            "CMAKE_CXX_STANDARD",
            "PROJECT_NAME",
            "CMAKE_INSTALL_PREFIX",
        ),
        operators = listOf(
            "=",
            "\u0024",
            "{",
            "}",
            "(",
            ")",
        ),
        lineComments = listOf(
            "#",
        ),
        blockComments = listOf(
            BlockCommentSpec(
                start = "#[",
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
        blockStyle = BlockStyle.NONE,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "^(add_executable|add_library|project)\\s*\\(",
                nameGroup = 1,
                description = "CMake command",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "^set\\s*\\(\\s*([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "CMake variable",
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
                title = "CMake section",
                body = listOf(
                    "\u00241",
                    "\u00240",
                ),
                description = "Insert a CMake section",
            ),
            SnippetSpec(
                trigger = "entry",
                title = "CMake entry",
                body = listOf(
                    "\u00241 = \u00242",
                    "\u00240",
                ),
                description = "Insert a CMake entry",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "CMake comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a CMake comment",
            ),
            SnippetSpec(
                trigger = "block",
                title = "CMake block",
                body = listOf(
                    "\u00241 {",
                    "  \u00240",
                    "}",
                ),
                description = "Insert a CMake block",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "cmake-debug-output",
                regex = "\\bmessage\\b",
                message = "Debug output via message should not ship in CMake",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "cmake-forbidden",
                regex = "file\\(GLOB",
                message = "'file(GLOB' is discouraged in CMake",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "cmake-glob-sources",
                regex = "file\\s*\\(\\s*GLOB",
                message = "Globbed sources miss new files at configure time",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "cmake-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in CMake source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "cmake-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in CMake",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "cmake_minimum_required(VERSION 3.20)",
            "project(greeter CXX)",
            "add_executable(greeter main.cpp)",
            "target_compile_features(greeter PRIVATE cxx_std_20)",
        ),
        debugPrintToken = "message",
        forbiddenTokens = listOf(),
    ),
)

/** Grammar sketch for CMake: declarations, statements and expressions. */
public fun cmakeGrammar(): Grammar = grammar("cmake", "Program") {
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

/** Gradle Kotlin DSL language definition for the expansion parser catalog. */
public val gradleSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "gradle",
        displayName = "Gradle Kotlin DSL",
        extensions = listOf(
            "gradle",
            "kts",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-gradle",
        ),
        aliases = listOf(
            "gradle",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "plugins",
            "dependencies",
            "repositories",
            "implementation",
            "api",
            "compileOnly",
            "runtimeOnly",
            "testImplementation",
            "testRuntimeOnly",
            "annotationProcessor",
            "kapt",
            "ksp",
            "android",
            "kotlin",
            "java",
            "application",
            "library",
            "composeOptions",
            "buildFeatures",
            "compileOptions",
            "defaultConfig",
            "buildTypes",
            "signingConfigs",
            "productFlavors",
            "sourceSets",
            "tasks",
            "register",
            "named",
            "configureEach",
        ),
        typeNames = setOf(
            "string",
            "boolean",
            "int",
            "list",
            "map",
        ),
        builtins = setOf(
            "mavenCentral",
            "google",
            "gradlePluginPortal",
            "mavenLocal",
            "flatDir",
        ),
        operators = listOf(
            "==",
            "!=",
            "<=",
            ">=",
            "&&",
            "||",
            "+=",
            "-=",
            "=",
            "<",
            ">",
            "+",
            "-",
            "*",
            "/",
            "%",
            "!",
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
                nested = true,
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
                kind = SymbolKind.SECTION,
                regex = "^([A-Za-z_][A-Za-z0-9_]*)\\s*\\{",
                nameGroup = 1,
                description = "Gradle block",
            ),
            DeclarationPattern(
                kind = SymbolKind.KEY,
                regex = "^\\s*(implementation|api|testImplementation)\\s*\\(",
                nameGroup = 1,
                description = "Gradle dependency",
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
                title = "Gradle Kotlin DSL function",
                body = listOf(
                    "fun \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Gradle Kotlin DSL function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Gradle Kotlin DSL conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "Gradle Kotlin DSL if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Gradle Kotlin DSL loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "Gradle Kotlin DSL for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Gradle Kotlin DSL class",
                body = listOf(
                    "class \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Gradle Kotlin DSL class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "gradle-debug-output",
                regex = "\\bprintln\\b",
                message = "Debug output via println should not ship in Gradle Kotlin DSL",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "gradle-forbidden",
                regex = "jcenter",
                message = "'jcenter' is discouraged in Gradle Kotlin DSL",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "gradle-jcenter",
                regex = "\\bjcenter\\s*\\(",
                message = "jcenter is shut down; use mavenCentral",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "gradle-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "Gradle Kotlin DSL type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "gradle-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in Gradle Kotlin DSL; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "gradle-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Gradle Kotlin DSL",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "plugins {",
            "    kotlin(\"jvm\") version \"2.1.0\"",
            "    application",
            "}",
            "repositories {",
            "    mavenCentral()",
            "}",
            "dependencies {",
            "    implementation(kotlin(\"stdlib\"))",
            "}",
        ),
        debugPrintToken = "println",
        forbiddenTokens = listOf(
            "jcenter",
        ),
    ),
)

/** Grammar sketch for Gradle Kotlin DSL: declarations, statements and expressions. */
public fun gradleGrammar(): Grammar = grammar("gradle", "Program") {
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
        alt("'('", "Expression", "Block")
        alt("')'", "Expression")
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

/** SQL language definition for the expansion parser catalog. */
public val sqlSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "sql",
        displayName = "SQL",
        extensions = listOf(
            "sql",
            "ddl",
            "dml",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-sql",
        ),
        aliases = listOf(
            "sql",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "select",
            "from",
            "where",
            "insert",
            "into",
            "values",
            "update",
            "set",
            "delete",
            "create",
            "table",
            "view",
            "index",
            "primary",
            "key",
            "foreign",
            "references",
            "not",
            "null",
            "unique",
            "check",
            "default",
            "join",
            "inner",
            "left",
            "right",
            "full",
            "outer",
            "on",
            "group",
            "by",
            "having",
            "order",
            "limit",
            "offset",
            "union",
            "all",
            "distinct",
            "as",
            "and",
            "or",
            "in",
            "is",
            "between",
            "like",
            "exists",
            "case",
            "when",
            "then",
            "else",
            "end",
            "begin",
            "commit",
            "rollback",
            "transaction",
            "grant",
            "revoke",
            "alter",
            "drop",
            "truncate",
        ),
        typeNames = setOf(
            "integer",
            "bigint",
            "smallint",
            "varchar",
            "text",
            "boolean",
            "timestamp",
            "date",
            "decimal",
            "numeric",
            "serial",
            "uuid",
            "jsonb",
        ),
        builtins = setOf(
            "count",
            "sum",
            "avg",
            "min",
            "max",
            "coalesce",
            "now",
            "current_timestamp",
            "lower",
            "upper",
            "length",
            "substring",
        ),
        operators = listOf(
            "<=",
            ">=",
            "<>",
            "!=",
            "=",
            "<",
            ">",
            "+",
            "-",
            "*",
            "/",
            "%",
            "||",
        ),
        lineComments = listOf(
            "--",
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
                quote = "'",
                multiline = false,
                escapes = false,
                prefixes = listOf(),
            ),
            StringSpec(
                quote = "\"",
                multiline = false,
                escapes = false,
                prefixes = listOf(),
            ),
        ),
        caseSensitive = false,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.NONE,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.SECTION,
                regex = "CREATE TABLE\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "SQL table",
            ),
            DeclarationPattern(
                kind = SymbolKind.RULE,
                regex = "^(SELECT|INSERT|UPDATE|DELETE)\\b",
                nameGroup = 1,
                description = "SQL statement",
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
                title = "SQL section",
                body = listOf(
                    "\u00241",
                    "\u00240",
                ),
                description = "Insert a SQL section",
            ),
            SnippetSpec(
                trigger = "entry",
                title = "SQL entry",
                body = listOf(
                    "\u00241 = \u00242",
                    "\u00240",
                ),
                description = "Insert a SQL entry",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "SQL comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a SQL comment",
            ),
            SnippetSpec(
                trigger = "block",
                title = "SQL block",
                body = listOf(
                    "\u00241 {",
                    "  \u00240",
                    "}",
                ),
                description = "Insert a SQL block",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "sql-forbidden",
                regex = "DROP",
                message = "'DROP' is discouraged in SQL",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "sql-select-star",
                regex = "SELECT\\s+\\*",
                message = "SELECT * breaks when columns change",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "sql-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in SQL source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "sql-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in SQL",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "CREATE TABLE greeter (",
            "    id SERIAL PRIMARY KEY,",
            "    name VARCHAR(80) NOT NULL",
            ");",
            "SELECT id, name FROM greeter WHERE name = 'Ada';",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(
            "DROP",
        ),
    ),
)

/** Grammar sketch for SQL: declarations, statements and expressions. */
public fun sqlGrammar(): Grammar = grammar("sql", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'SELECT'", "Identifier", "Block")
        alt("'FROM'", "Identifier", "Group", "Block")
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
        alt("'WHERE'", "Expression", "Block")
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
