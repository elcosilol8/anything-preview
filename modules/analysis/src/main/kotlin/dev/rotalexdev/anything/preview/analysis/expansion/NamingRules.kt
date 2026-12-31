package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Severity

/*
 * naming rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * Class names start with an uppercase letter.
 */
public class NameClassLowercaseRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-class-lowercase",
        code = "NAME_CLASS_LOWERCASE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.STYLE,
        title = "Class name lowercase",
        description = "Class names start with an uppercase letter.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "class userRepository",
        goodExample = "class UserRepository",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Class " + match.group(1) + " should start uppercase")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bclass\\s+([a-z]\\w*)")
    }
}

/**
 * Kotlin interfaces do not use the I prefix.
 */
public class NameInterfacePrefixIRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-interface-prefix-i",
        code = "NAME_INTERFACE_PREFIX_I",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Interface I prefix",
        description = "Kotlin interfaces do not use the I prefix.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "interface IUserRepository",
        goodExample = "interface UserRepository",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Interface " + match.group(1) + " should not use I prefix")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\binterface\\s+(I[A-Z]\\w*)")
    }
}

/**
 * Object names start uppercase.
 */
public class NameObjectLowercaseRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-object-lowercase",
        code = "NAME_OBJECT_LOWERCASE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.STYLE,
        title = "Object name lowercase",
        description = "Object names start uppercase.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "object appConfig",
        goodExample = "object AppConfig",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Object " + match.group(1) + " should start uppercase")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bobject\\s+([a-z]\\w*)")
    }
}

/**
 * Function names start lowercase.
 */
public class NameFunctionUppercaseRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-function-uppercase",
        code = "NAME_FUNCTION_UPPERCASE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.STYLE,
        title = "Function name uppercase",
        description = "Function names start lowercase.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "fun LoadUser()",
        goodExample = "fun loadUser()",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Function " + match.group(1) + " should start lowercase")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bfun\\s+([A-Z]\\w*)\\s*\\(")
    }
}

/**
 * Properties start lowercase unless const.
 */
public class NamePropertyUppercaseRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-property-uppercase",
        code = "NAME_PROPERTY_UPPERCASE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Property name uppercase",
        description = "Properties start lowercase unless const.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "val UserName = \"x\"",
        goodExample = "val userName = \"x\"",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Property " + match.group(1) + " should start lowercase")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bval\\s+([A-Z][a-z]\\w*)\\s*[:=]")
    }
}

/**
 * const val names are SCREAMING_SNAKE_CASE.
 */
public class NameConstNotScreamingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-const-not-screaming",
        code = "NAME_CONST_NOT_SCREAMING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "const not SCREAMING_SNAKE",
        description = "const val names are SCREAMING_SNAKE_CASE.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "const val maxRetries = 3",
        goodExample = "const val MAX_RETRIES = 3",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "const " + match.group(1) + " should be SCREAMING_SNAKE_CASE")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("const\\s+val\\s+([a-z]\\w*)")
    }
}

/**
 * Enum entries are SCREAMING_SNAKE_CASE.
 */
public class NameEnumEntryCaseRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-enum-entry-case",
        code = "NAME_ENUM_ENTRY_CASE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Enum entry case",
        description = "Enum entries are SCREAMING_SNAKE_CASE.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "enum class State { Loading }",
        goodExample = "enum class State { LOADING }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val enumPattern = Regex("""enum\s+class\s+\w+[^\{]*\{""")
        for (match in enumPattern.findAll(masked)) {
            context.checkCancelled()
            val open = masked.indexOf('{', match.range.first)
            val close = KotlinScanner.matchingBrace(masked, open)
            if (close < 0) continue
            val body = masked.substring(open + 1, close)
            val entriesPart = body.substringBefore(';')
            for (entry in entriesPart.split(',')) {
                val name = entry.trim().substringBefore('(').trim()
                if (name.isEmpty()) continue
                if (!name.matches(Regex("[A-Z][A-Z0-9_]*"))) {
                    context.reportAt(
                        descriptor,
                        name,
                        "Enum entry $name should be SCREAMING_SNAKE_CASE",
                    )
                }
            }
        }
    }
}

/**
 * Type parameters are single uppercase letters or descriptive T-prefixed.
 */
public class NameTypeParameterRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-type-parameter",
        code = "NAME_TYPE_PARAMETER",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Type parameter name",
        description = "Type parameters are single uppercase letters or descriptive T-prefixed.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "class Box<item>",
        goodExample = "class Box<T> or Box<TItem>",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Type parameter " + match.group(1) + " should be uppercase")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("class\\s+\\w+\\s*<\\s*([a-z]\\w*)")
    }
}

/**
 * Package names avoid underscores.
 */
public class NamePackageUnderscoreRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-package-underscore",
        code = "NAME_PACKAGE_UNDERSCORE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Package underscore",
        description = "Package names avoid underscores.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "package com.example.my_app",
        goodExample = "package com.example.myapp",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val pkg = KotlinScanner.packageName(file.text) ?: return
        if ("_" in pkg) {
            context.reportAt(
                descriptor,
                "package $pkg",
                "Package $pkg contains underscores",
            )
        }
    }
}

/**
 * Kotlin file names are PascalCase without underscores.
 */
public class NameFileUnderscoreRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-file-underscore",
        code = "NAME_FILE_UNDERSCORE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "File name underscore",
        description = "Kotlin file names are PascalCase without underscores.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "user_repository.kt",
        goodExample = "UserRepository.kt",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val fileName = file.path.substringAfterLast('/')
        if ("_" in fileName.removeSuffix(".kt")) {
            context.reportFile(
                descriptor,
                "File name $fileName contains underscores",
            )
        }
    }
}

/**
 * Test files end with Test or Tests.
 */
public class NameTestFileSuffixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-test-file-suffix",
        code = "NAME_TEST_FILE_SUFFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Test file naming",
        description = "Test files end with Test or Tests.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "UserRepositorySpec.kt in test",
        goodExample = "UserRepositoryTest.kt",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("/test" !in file.path) return
        val fileName = file.path.substringAfterLast('/')
        if (!fileName.endsWith("Test.kt") &&
            !fileName.endsWith("Tests.kt") &&
            "Test" !in fileName
        ) {
            context.reportFile(
                descriptor,
                "Test file $fileName should end with Test",
            )
        }
    }
}

/**
 * Negated boolean names cause double negatives.
 */
public class NameBooleanNegativeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-boolean-negative",
        code = "NAME_BOOLEAN_NEGATIVE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Negative boolean name",
        description = "Negated boolean names cause double negatives.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "val isNotVisible",
        goodExample = "val isHidden or isVisible",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Negative boolean name " + match.group(1))
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bval\\s+(isNot\\w+|hasNo\\w+|cannot\\w*|isDisabled)\\b")
    }
}

/**
 * Collection properties use plural names.
 */
public class NameCollectionSingularRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-collection-singular",
        code = "NAME_COLLECTION_SINGULAR",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Collection singular name",
        description = "Collection properties use plural names.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "val user: List<User>",
        goodExample = "val users: List<User>",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Collection " + match.group(1) + " should be plural")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bval\\s+([a-z]+)\\s*:\\s*(List|Set|Collection)<")
    }
}

/**
 * Maps read better named by key/value meaning.
 */
public class NameMapSuffixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-map-suffix",
        code = "NAME_MAP_SUFFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Map name clarity",
        description = "Maps read better named by key/value meaning.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "val data: Map<String, User>",
        goodExample = "val usersById: Map<String, User>",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Map " + match.group(1) + " should say what it maps")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bval\\s+(data|map|items|values)\\s*:\\s*Map<")
    }
}

/**
 * Callback parameters read as onEvent lambdas.
 */
public class NameCallbackSuffixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-callback-suffix",
        code = "NAME_CALLBACK_SUFFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Callback naming",
        description = "Callback parameters read as onEvent lambdas.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "val clickHandler: () -> Unit",
        goodExample = "val onClick: () -> Unit",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Callback " + match.group(1) + " should be onX style")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bval\\s+(\\w+Handler)\\s*:\\s*\\(")
    }
}

/**
 * Impl suffix adds no information; name by behavior.
 */
public class NameImplSuffixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-impl-suffix",
        code = "NAME_IMPL_SUFFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Impl suffix",
        description = "Impl suffix adds no information; name by behavior.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "class UserRepositoryImpl",
        goodExample = "class RemoteUserRepository",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Class " + match.group(1) + " uses Impl suffix")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bclass\\s+(\\w+Impl)\\b")
    }
}

/**
 * Manager is vague; name the responsibility.
 */
public class NameManagerSuffixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-manager-suffix",
        code = "NAME_MANAGER_SUFFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Manager suffix",
        description = "Manager is vague; name the responsibility.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "class DataManager",
        goodExample = "class UserStore",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 3) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many Manager classes; name responsibilities (" + matches.size + " occurrences, limit 3)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bclass\\s+\\w+Manager\\b")
    }
}

/**
 * Util classes collect unrelated functions; use extensions.
 */
public class NameUtilSuffixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-util-suffix",
        code = "NAME_UTIL_SUFFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Util suffix",
        description = "Util classes collect unrelated functions; use extensions.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "object StringUtil",
        goodExample = "extension functions",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), match.group(2) + " suggests a grab-bag; prefer extensions")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\b(object|class)\\s+(\\w+(Util|Utils|Helper|Helpers))\\b")
    }
}

/**
 * Base prefix hides the abstraction role.
 */
public class NameBasePrefixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-base-prefix",
        code = "NAME_BASE_PREFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Base prefix",
        description = "Base prefix hides the abstraction role.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "abstract class BaseActivity",
        goodExample = "abstract class AppActivity",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Class " + match.group(1) + " uses Base prefix")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bclass\\s+(Base[A-Z]\\w*)")
    }
}

/**
 * Abstract prefix duplicates the modifier.
 */
public class NameAbstractPrefixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-abstract-prefix",
        code = "NAME_ABSTRACT_PREFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Abstract prefix",
        description = "Abstract prefix duplicates the modifier.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "abstract class AbstractRepository",
        goodExample = "abstract class Repository",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Class " + match.group(1) + " uses Abstract prefix")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bclass\\s+(Abstract[A-Z]\\w*)")
    }
}

/**
 * Data suffix is noise on data classes.
 */
public class NameDataClassSuffixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-data-class-suffix",
        code = "NAME_DATA_CLASS_SUFFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Data suffix",
        description = "Data suffix is noise on data classes.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "data class UserData",
        goodExample = "data class User",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Data class " + match.group(1) + " has redundant Data suffix")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("data\\s+class\\s+(\\w+Data)\\b")
    }
}

/**
 * Functions should start with a verb.
 */
public class NameFunctionVerbRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-function-verb",
        code = "NAME_FUNCTION_VERB",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Function verb",
        description = "Functions should start with a verb.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "fun user()",
        goodExample = "fun loadUser()",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 3) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Functions named as nouns (" + matches.size + " occurrences, limit 3)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bfun\\s+(data|info|result|value|item)\\s*\\(")
    }
}

/**
 * Parameters deserve descriptive names outside math.
 */
public class NameParameterSingleLetterRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-parameter-single-letter",
        code = "NAME_PARAMETER_SINGLE_LETTER",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Single-letter parameter",
        description = "Parameters deserve descriptive names outside math.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "fun load(x: String)",
        goodExample = "fun load(userId: String)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 6) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many single-letter parameters (" + matches.size + " occurrences, limit 6)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\(\\s*[a-z]\\s*:\\s*[A-Z]")
    }
}

/**
 * Naming values after builtins (list, map, string) confuses readers.
 */
public class NameShadowedBuiltinRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "name-shadowed-builtin",
        code = "NAME_SHADOWED_BUILTIN",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.STYLE,
        title = "Shadowing builtin",
        description = "Naming values after builtins (list, map, string) confuses readers.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "val list = users",
        goodExample = "val users = loadUsers()",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Name " + match.group(1) + " shadows a builtin concept")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bval\\s+(list|map|set|string|int|boolean|array|object|class)\\s*[:=]")
    }
}

/**
 * All naming rules in this file.
 */
public fun namingRules(): List<ExpansionRule> = listOf(
    NameClassLowercaseRule(),
    NameInterfacePrefixIRule(),
    NameObjectLowercaseRule(),
    NameFunctionUppercaseRule(),
    NamePropertyUppercaseRule(),
    NameConstNotScreamingRule(),
    NameEnumEntryCaseRule(),
    NameTypeParameterRule(),
    NamePackageUnderscoreRule(),
    NameFileUnderscoreRule(),
    NameTestFileSuffixRule(),
    NameBooleanNegativeRule(),
    NameCollectionSingularRule(),
    NameMapSuffixRule(),
    NameCallbackSuffixRule(),
    NameImplSuffixRule(),
    NameManagerSuffixRule(),
    NameUtilSuffixRule(),
    NameBasePrefixRule(),
    NameAbstractPrefixRule(),
    NameDataClassSuffixRule(),
    NameFunctionVerbRule(),
    NameParameterSingleLetterRule(),
    NameShadowedBuiltinRule(),
)
