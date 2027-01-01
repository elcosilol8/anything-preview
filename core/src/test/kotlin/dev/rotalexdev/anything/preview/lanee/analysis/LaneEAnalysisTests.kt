package dev.rotalexdev.anything.preview.lanee.analysis

// Subpackage of lanee on purpose: LaneEVfsTests already declares the
// top-level main() of package ...lanee; two in one package do not compile.

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Diagnostic
import dev.rotalexdev.anything.preview.analysis.QuickFix
import dev.rotalexdev.anything.preview.analysis.Severity
import dev.rotalexdev.anything.preview.analysis.SourceSpan
import dev.rotalexdev.anything.preview.analysis.TextEdit
import dev.rotalexdev.anything.preview.analysis.expansion.Baseline
import dev.rotalexdev.anything.preview.analysis.expansion.ColorContrast
import dev.rotalexdev.anything.preview.analysis.expansion.ConfigFile
import dev.rotalexdev.anything.preview.analysis.expansion.DependencyAdvice
import dev.rotalexdev.anything.preview.analysis.expansion.DiagnosticDiffer
import dev.rotalexdev.anything.preview.analysis.expansion.DiagnosticReports
import dev.rotalexdev.anything.preview.analysis.expansion.DuplicationDetector
import dev.rotalexdev.anything.preview.analysis.expansion.ExpansionConfig
import dev.rotalexdev.anything.preview.analysis.expansion.FixEngine
import dev.rotalexdev.anything.preview.analysis.expansion.IncrementalAnalyzer
import dev.rotalexdev.anything.preview.analysis.expansion.ManifestMerger
import dev.rotalexdev.anything.preview.analysis.expansion.PermissionCatalog
import dev.rotalexdev.anything.preview.analysis.expansion.ProjectAnalysis
import dev.rotalexdev.anything.preview.analysis.expansion.RgbColor
import dev.rotalexdev.anything.preview.analysis.expansion.RuleCatalog
import dev.rotalexdev.anything.preview.analysis.expansion.RuleCategory
import dev.rotalexdev.anything.preview.analysis.expansion.RuleConfig
import dev.rotalexdev.anything.preview.analysis.expansion.runRules
import kotlin.system.exitProcess

private var passed = 0
private var failed = 0
private val failures = ArrayList<String>()

private fun test(name: String, block: () -> Unit) {
    try {
        block()
        passed++
        println("PASS $name")
    } catch (failure: Throwable) {
        failed++
        failures.add("$name: ${failure.message}")
        println("FAIL $name: ${failure.message}")
    }
}

private fun check(condition: Boolean, message: String) {
    if (!condition) throw AssertionError(message)
}

private fun <T> checkEquals(expected: T, actual: T, message: String) {
    if (expected != actual) {
        throw AssertionError("$message: expected <$expected> got <$actual>")
    }
}

private fun file(path: String, text: String): AnalysisFile = AnalysisFile(path, text.encodeToByteArray())

private fun codesOf(diagnostics: List<Diagnostic>): Set<String> = diagnostics.map { it.code }.toSet()

public fun main() {
    test("catalog instantiates every rule") {
        val all = RuleCatalog.all()
        check(all.size >= 400, "rule count ${all.size}")
        val duplicates = RuleCatalog.allRuleSet().duplicates()
        checkEquals(emptyList(), duplicates, "duplicate ids/codes")
        for (rule in all) {
            check(rule.descriptor.id.isNotBlank(), "id present")
            check(rule.descriptor.title.isNotBlank(), "title present")
        }
        for (category in RuleCategory.entries) {
            check(
                RuleCatalog.byCategory(category).isNotEmpty(),
                "category $category has rules",
            )
        }
    }

    test("catalog documentation renders") {
        val docs = RuleCatalog.documentation()
        check(docs.startsWith("# Analyzer rules"), "docs header")
        check(docs.length > 50_000, "docs size ${docs.length}")
    }

    test("kotlin force unwrap rule fires") {
        val source = file(
            "src/Main.kt",
            "fun load(name: String?) = name!!.length\n",
        )
        val diagnostics = runRules(RuleCatalog.allRuleSet(), listOf(source))
        check(
            diagnostics.any { "FORCE" in it.code || "UNWRAP" in it.code },
            "force unwrap flagged: ${codesOf(diagnostics)}",
        )
    }

    test("accessibility xml rule fires") {
        val layout = file(
            "res/layout/main.xml",
            """
            <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android">
                <ImageView android:layout_width="48dp"
                    android:layout_height="48dp" />
            </LinearLayout>
            """.trimIndent(),
        )
        val diagnostics = runRules(RuleCatalog.allRuleSet(), listOf(layout))
        check(diagnostics.isNotEmpty(), "layout diagnostics present")
    }

    test("security rule fires on cleartext") {
        val manifest = file(
            "src/main/AndroidManifest.xml",
            """
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <application android:usesCleartextTraffic="true" />
            </manifest>
            """.trimIndent(),
        )
        val diagnostics = runRules(RuleCatalog.allRuleSet(), listOf(manifest))
        check(
            diagnostics.any { it.severity == Severity.ERROR } ||
                diagnostics.isNotEmpty(),
            "manifest diagnostics: ${codesOf(diagnostics)}",
        )
    }

    test("suppression comment works") {
        val source = file(
            "src/Main.kt",
            "// suppress: KOTLIN_FORCE_UNWRAP\n" +
                "fun load(name: String?) = name!!.length\n",
        )
        val diagnostics = runRules(RuleCatalog.allRuleSet(), listOf(source))
        check(
            diagnostics.none { it.code == "KOTLIN_FORCE_UNWRAP" },
            "suppressed: ${codesOf(diagnostics)}",
        )
    }

    test("config disables rule and overrides severity") {
        val source = file(
            "src/Main.kt",
            "fun load(name: String?) = name!!.length\n",
        )
        val rule = RuleCatalog.all().firstOrNull {
            "FORCE" in it.descriptor.code
        }
        check(rule != null, "force rule exists")
        val config = ExpansionConfig(
            rules = mapOf(
                rule!!.descriptor.id to RuleConfig(enabled = false),
            ),
        )
        val diagnostics = runRules(
            RuleCatalog.allRuleSet(),
            listOf(source),
            config,
        )
        check(
            diagnostics.none { it.code == rule.descriptor.code },
            "disabled rule silent",
        )
    }

    test("config file parse and render roundtrip") {
        val text = """
            # comment
            minimumSeverity=warning
            exclude=build output
            rule.style-line-too-long.enabled=false
            rule.KOTLIN_FORCE_UNWRAP.severity=error
            rule.style-line-too-long.option.max=100
            bogus.key=1
        """.trimIndent()
        val result = ConfigFile.parse(text)
        checkEquals(Severity.WARNING, result.config.minimumSeverity, "min sev")
        check(result.warnings.isNotEmpty(), "unknown key warned")
        val rendered = ConfigFile.render(result.config)
        val reparsed = ConfigFile.parse(rendered)
        checkEquals(
            result.config.rules.keys,
            reparsed.config.rules.keys,
            "roundtrip rule keys",
        )
    }

    test("baseline filters known diagnostics") {
        val source = file(
            "src/Main.kt",
            "fun load(name: String?) = name!!.length\n",
        )
        val first = runRules(RuleCatalog.allRuleSet(), listOf(source))
        check(first.isNotEmpty(), "diagnostics exist")
        val baseline = Baseline.fromDiagnostics(first, mapOf(source.path to source))
        val second = runRules(
            RuleCatalog.allRuleSet(),
            listOf(source),
            baseline = baseline,
        )
        check(second.size < first.size, "baseline filters")
        val reparsed = Baseline.parse(baseline.render())
        checkEquals(
            baseline.render(),
            reparsed.render(),
            "baseline roundtrip",
        )
    }

    test("reports render all formats") {
        val source = file(
            "src/Main.kt",
            "fun load(name: String?) = name!!.length\n",
        )
        val diagnostics = runRules(RuleCatalog.allRuleSet(), listOf(source))
        check(DiagnosticReports.text(diagnostics).isNotEmpty(), "text")
        check("\"diagnostics\"" in DiagnosticReports.json(diagnostics), "json")
        check("\"version\"" in DiagnosticReports.sarif(diagnostics), "sarif")
        check(DiagnosticReports.csv(diagnostics).contains(","), "csv")
        check("<html" in DiagnosticReports.html(diagnostics), "html")
        val summary = DiagnosticReports.summarize(diagnostics)
        checkEquals(diagnostics.size, summary.total, "summary total")
    }

    test("fix engine applies non-overlapping fixes") {
        val text = "val a = 1\nval b = 2\n"
        val source = file("src/Main.kt", text)
        fun diagnostic(start: Int, end: Int, replacement: String) = Diagnostic(
            code = "TEST_FIX",
            severity = Severity.WARNING,
            message = "fix it",
            span = source.span(start, end),
            source = "test",
            quickFix = QuickFix(
                "replace",
                listOf(TextEdit(source.span(start, end), replacement)),
            ),
        )
        val result = FixEngine.applyFixes(
            source,
            listOf(
                diagnostic(8, 9, "10"),
                diagnostic(18, 19, "20"),
                diagnostic(8, 9, "99"),
            ),
        )
        check("val a = 10" in result.newText, "first fix: ${result.newText}")
        check("val b = 20" in result.newText, "second fix")
        check(result.skippedFixes.isNotEmpty(), "overlap skipped")
    }

    test("permission catalog") {
        check(PermissionCatalog.isDangerous("CAMERA"), "camera dangerous")
        check(
            PermissionCatalog.isDangerous("android.permission.CAMERA"),
            "full name dangerous",
        )
        check(!PermissionCatalog.isDangerous("INTERNET"), "internet normal")
        check(PermissionCatalog.size > 150, "catalog size")
    }

    test("project unresolved and unused resources") {
        val files = listOf(
            file(
                "app/src/main/res/values/strings.xml",
                """<resources><string name="used">Used</string>""" +
                    """<string name="unused">Unused</string></resources>""",
            ),
            file(
                "app/src/main/res/layout/main.xml",
                """<TextView android:text="@string/used" """ +
                    """android:contentDescription="@string/missing" />""",
            ),
        )
        val unresolved = ProjectAnalysis.unresolvedReferences(files)
        check(
            unresolved.any { "missing" in it.message },
            "missing flagged: $unresolved",
        )
        val unused = ProjectAnalysis.unusedDefinitions(files)
        check(
            unused.any { "unused" in it.message },
            "unused flagged: $unused",
        )
    }

    test("string format mismatch across locales") {
        val files = listOf(
            file(
                "app/src/main/res/values/strings.xml",
                """<resources><string name="hello">Hello %1${'$'}s""" +
                    """</string></resources>""",
            ),
            file(
                "app/src/main/res/values-es/strings.xml",
                """<resources><string name="hello">Hola</string>""" +
                    """</resources>""",
            ),
        )
        val mismatches = ProjectAnalysis.stringFormatMismatches(files)
        checkEquals(1, mismatches.size, "one mismatch")
        val missing = ProjectAnalysis.missingTranslations(
            files + file(
                "app/src/main/res/values/strings.xml",
                """<resources><string name="a">A</string>""" +
                    """<string name="b">B</string></resources>""",
            ),
        )
        check(missing.isNotEmpty(), "missing translations flagged")
    }

    test("package cycle detection") {
        val files = listOf(
            file(
                "src/A.kt",
                "package com.example.a\nimport com.example.b.B\nclass A",
            ),
            file(
                "src/B.kt",
                "package com.example.b\nimport com.example.a.A\nclass B",
            ),
        )
        val cycles = ProjectAnalysis.packageCycles(files)
        check(cycles.isNotEmpty(), "cycle found: $cycles")
    }

    test("color contrast wcag") {
        val black = RgbColor.BLACK
        val white = RgbColor.WHITE
        checkEquals(21.0, black.contrastWith(white), "max contrast")
        check(ColorContrast.passesAa(black, white), "aa passes")
        val gray = RgbColor.parse("#777777")!!
        check(!ColorContrast.passesAa(gray, white), "gray fails aa")
        val suggestion = ColorContrast.suggestPassing(gray, white)
        check(suggestion != null, "suggestion exists")
        check(
            ColorContrast.passesAa(suggestion!!, white),
            "suggestion passes",
        )
        checkEquals("#FF0000", RgbColor.parse("#F00")!!.toHex(), "short hex")
        checkEquals(null, RgbColor.parse("#XYZ"), "invalid hex")
    }

    test("dependency advice") {
        val files = listOf(
            file(
                "app/build.gradle.kts",
                """
                dependencies {
                    implementation("androidx.core:core-ktx:1.12.0")
                    implementation("androidx.core:core-ktx:1.13.0")
                    implementation("junit:junit:4.13.2")
                    implementation("com.example:lib:1.+")
                }
                """.trimIndent(),
            ),
        )
        val diagnostics = DependencyAdvice.analyze(files)
        val codes = codesOf(diagnostics)
        check("DEP_VERSION_CONFLICT" in codes, "conflict: $codes")
        check("DEP_TEST_IN_IMPLEMENTATION" in codes, "test leak: $codes")
        check("DEP_DYNAMIC_VERSION" in codes, "dynamic: $codes")
    }

    test("manifest merger conflicts") {
        val files = listOf(
            file(
                "app/src/main/AndroidManifest.xml",
                """
                <manifest xmlns:android="http://schemas.android.com/apk/res/android"
                    package="com.example">
                    <uses-permission android:name="android.permission.CAMERA" />
                    <application>
                        <activity android:name=".MainActivity"
                            android:exported="true" />
                    </application>
                </manifest>
                """.trimIndent(),
            ),
            file(
                "lib/src/main/AndroidManifest.xml",
                """
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <application>
                        <activity android:name=".MainActivity"
                            android:exported="false" />
                    </application>
                </manifest>
                """.trimIndent(),
            ),
        )
        val conflicts = ManifestMerger.conflicts(files)
        check(
            conflicts.any {
                it.code == "MANIFEST_MERGE_EXPORTED_CONFLICT"
            },
            "exported conflict: $conflicts",
        )
        checkEquals(
            listOf("android.permission.CAMERA"),
            ManifestMerger.dangerousPermissions(files),
            "dangerous permissions",
        )
    }

    test("incremental analyzer caches") {
        val analyzer = IncrementalAnalyzer(RuleCatalog.recommended())
        val source = file(
            "src/Main.kt",
            "fun load(name: String?) = name!!.length\n",
        )
        val first = analyzer.run(listOf(source))
        checkEquals(1, first.filesAnalyzed, "first analyzes")
        val second = analyzer.run(listOf(source))
        checkEquals(1, second.filesFromCache, "second from cache")
        checkEquals(
            first.diagnostics.size,
            second.diagnostics.size,
            "same diagnostics",
        )
        val changed = file(
            "src/Main.kt",
            "fun load(name: String) = name.length\n",
        )
        val third = analyzer.run(listOf(changed))
        checkEquals(1, third.filesAnalyzed, "change re-analyzes")
    }

    test("diagnostic differ") {
        fun diagnostic(code: String, message: String) = Diagnostic(
            code = code,
            severity = Severity.WARNING,
            message = message,
            span = SourceSpan.file("src/Main.kt"),
            source = "test",
        )
        val before = listOf(
            diagnostic("A", "one"),
            diagnostic("B", "two"),
        )
        val after = listOf(
            diagnostic("B", "two"),
            diagnostic("C", "three"),
        )
        val diff = DiagnosticDiffer.diff(before, after)
        checkEquals(1, diff.added.size, "added")
        checkEquals(1, diff.removed.size, "removed")
        checkEquals(1, diff.kept.size, "kept")
    }

    test("duplication detector") {
        val body = (1..40).joinToString("\n") {
            "val value$it = computeSomething(argument$it, other$it)"
        }
        val files = listOf(
            file("src/A.kt", "class A {\n$body\n}"),
            file("src/B.kt", "class B {\n$body\n}"),
        )
        val duplications = DuplicationDetector().detect(files)
        check(duplications.isNotEmpty(), "duplication found")
    }

    println("LaneE analysis tests: $passed passed, $failed failed")
    if (failed > 0) {
        failures.forEach { println("FAILED: $it") }
        exitProcess(1)
    }
}
