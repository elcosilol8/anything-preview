package dev.rotalexdev.anything.preview.platform.expansion.laneb.parser

import dev.rotalexdev.anything.preview.platform.DocumentChange
import dev.rotalexdev.anything.preview.platform.DocumentId
import dev.rotalexdev.anything.preview.platform.DocumentSnapshot
import dev.rotalexdev.anything.preview.platform.Severity
import dev.rotalexdev.anything.preview.platform.TextEdit
import dev.rotalexdev.anything.preview.platform.TextRange
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.CstBuilder
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.ExpressionEvaluator
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.ExpressionParser
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.LanguageIncrementalParser
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.LanguageSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.MetricsEngine
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.Reindenter
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.SemanticHighlight
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.SymbolKind
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.TokenKind
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.TreeQuery
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.folding
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.identifiersIn
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.outline
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.parseCst
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.tokenize
import dev.rotalexdev.anything.preview.platform.expansion.parser.diagnostics.DiagnosticReport
import dev.rotalexdev.anything.preview.platform.expansion.parser.diagnostics.SemanticAnalyzer
import dev.rotalexdev.anything.preview.platform.expansion.parser.diagnostics.analyzeSemantics
import dev.rotalexdev.anything.preview.platform.expansion.parser.diagnostics.diagnose
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.*
import dev.rotalexdev.anything.preview.platform.expansion.parser.grammar.Grammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.grammar.GrammarText
import dev.rotalexdev.anything.preview.platform.expansion.parser.grammar.grammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.languages.*
import dev.rotalexdev.anything.preview.platform.expansion.parser.snapshot.DiffKind
import dev.rotalexdev.anything.preview.platform.expansion.parser.snapshot.LineDiff
import dev.rotalexdev.anything.preview.platform.expansion.parser.snapshot.SnapshotFingerprint
import dev.rotalexdev.anything.preview.platform.expansion.parser.snapshot.SnapshotHistory
import dev.rotalexdev.anything.preview.platform.expansion.parser.snapshot.SnapshotJournal
import dev.rotalexdev.anything.preview.platform.expansion.parser.snapshot.ThreeWayMerge
import kotlin.system.exitProcess

/** Lane B parser expansion tests: core engines plus every catalog language. */
private var checks = 0
private var failures = 0

private fun check(name: String, condition: Boolean) {
    checks++
    if (!condition) {
        failures++
        println("FAIL: $name")
    }
}

private fun <T> eq(name: String, expected: T, actual: T) {
    checks++
    if (expected != actual) {
        failures++
        println("FAIL: $name expected <$expected> but was <$actual>")
    }
}
private fun testLexer() {
    val kotlin = kotlinSpec
    val lex = kotlin.tokenize("val answer = 0x2A // hex\nval text = \"a\\\"b\"")
    eq("lexer number", listOf("0x2A"), lex.tokensOfKind(TokenKind.NUMBER).map { it.text })
    check("lexer comment", lex.tokensOfKind(TokenKind.COMMENT).isNotEmpty())
    check("lexer string escape", lex.tokensOfKind(TokenKind.STRING).any { it.text.contains("a") })
    check("lexer keyword", lex.tokensOfKind(TokenKind.KEYWORD).any { it.text == "val" })
    val nested = kotlin.tokenize("/* outer /* inner */ still comment */ val x = 1")
    eq("nested comment tokens", 1, nested.tokensOfKind(TokenKind.COMMENT).size)
    val unterminated = kotlin.tokenize("val s = \"oops")
    check("unterminated string diagnostic", unterminated.hasErrors)
    val python = pythonSpec.tokenize("def greet(name):\n    return 'hi'  # comment")
    check("python keywords", python.tokensOfKind(TokenKind.KEYWORD).map { it.text }.contains("def"))
    val sql = sqlSpec.tokenize("select id from users where name = 'Ada'")
    check("sql case-insensitive keywords", sql.tokensOfKind(TokenKind.KEYWORD).size >= 3)
    eq("identifiers helper", listOf("answer", "text"), kotlin.identifiersIn("val answer = text"))
}

private fun testCstAndOutline() {
    val source = "class Greeter {\n    fun greet(): String {\n        return \"Hello\"\n    }\n}\n"
    val result = kotlinSpec.parseCst(source)
    check("cst no errors", result.diagnostics.none { it.severity == Severity.ERROR })
    check("cst has blocks", result.root.findAll("block").isNotEmpty())
    check("cst node count", result.root.nodeCount > 10)
    check("cst dump mentions block", result.root.dump().contains("block"))
    val outline = kotlinSpec.outline(source)
    check("outline finds class", outline.any { it.name == "Greeter" && it.kind == SymbolKind.CLASS })
    check("outline finds function", outline.any { it.name == "greet" })
    val folding = kotlinSpec.folding(source)
    check("folding ranges", folding.isNotEmpty() && folding.all { it.isMultiLine })
    val builder = CstBuilder(kotlinSpec)
    val openOffset = source.indexOf('{')
    check("matching delimiter", builder.matchingDelimiter(source, openOffset) != null)
    check("selection ranges", builder.selectionRanges(source, source.indexOf("greet")).size >= 2)
    val broken = kotlinSpec.parseCst("class Broken {\n")
    check("unclosed delimiter diagnostic", broken.diagnostics.any { it.code == "parse.unclosed-delimiter" })
    val extra = kotlinSpec.parseCst("val x = 1 }\n")
    check("unmatched delimiter diagnostic", extra.diagnostics.any { it.code == "parse.unmatched-delimiter" })
    val semantic = SemanticHighlight.tokensFor(kotlinSpec, source)
    val decoded = SemanticHighlight.deltaDecode(SemanticHighlight.deltaEncode(semantic))
    eq("semantic delta roundtrip", semantic.sortedWith(compareBy({ it.line }, { it.column })), decoded)
}

private fun testIncremental() {
    val parser = LanguageIncrementalParser(kotlinSpec)
    val original = DocumentSnapshot.of(
        "Main.kt",
        "class Greeter {\n    fun greet(): String {\n        return \"Hello\"\n    }\n}\n",
    )
    val first = parser.parse(original)
    eq("incremental first version", 0L, first.version)
    val change = DocumentChange(
        original.id,
        original.version,
        TextEdit.replace(TextRange(original.text.indexOf("Hello"), original.text.indexOf("Hello") + 5), "Hola"),
    )
    val edited = original.apply(change)
    val second = parser.reparse(first, change, edited)
    eq("incremental second version", 1L, second.version)
    check("incremental reused tokens", second.reusedNodes > 0)
    check("incremental reparsed range", second.reparsedRange != null)
    val full = LanguageIncrementalParser(kotlinSpec).parse(edited)
    eq("incremental equals full parse", full.root.structuralHash(), second.root.structuralHash())
    check("reuse ratio positive", parser.stats().reuseRatio > 0.0)
    parser.invalidate(original.id)
    check("cache invalidated", parser.cachedDocuments().isEmpty())
}

private fun testGrammar() {
    val grammar = grammar("expr", "Expr") {
        rule("Expr") {
            alt("Term", "ExprTail")
        }
        rule("ExprTail") {
            alt("'+'", "Term", "ExprTail")
            epsilon()
        }
        rule("Term") {
            alt("'number'")
            alt("'('", "Expr", "')'")
        }
    }
    check("grammar validates", grammar.validate().isEmpty())
    check("grammar nullable", "ExprTail" in grammar.nullable())
    check("grammar first", grammar.firstSets().getValue("Expr").contains("number"))
    check("grammar follow", grammar.followSets().getValue("Expr").contains("$"))
    check("grammar ll1", grammar.isLL1())
    check("grammar render", grammar.render().contains("Expr ::="))
    val parsed = GrammarText.parse("mini", "S ::= 'a' S | epsilon")
    check("grammar text parse", parsed.validate().isEmpty() && "S" in parsed.nullable())
    val broken = grammar("broken", "Missing") {
        rule("Other") {
            alt("Undefined")
        }
    }
    check("grammar detects problems", broken.validate().isNotEmpty())
}

private fun testSnapshotTools() {
    val diff = LineDiff.diff("a\nb\nc", "a\nx\nc\nd")
    eq("diff added", 2, diff.added)
    eq("diff removed", 1, diff.removed)
    check("diff render", diff.render().contains("+ x"))
    check("diff single edit", diff.asSingleEdit("a\nb", "a\nx") != null)
    val words = LineDiff.wordDiff("hello brave world", "hello new world")
    check("word diff", words.any { it.kind == DiffKind.ADDED && it.text == "new" })
    val history = SnapshotHistory(DocumentId("a.kt"))
    history.record(DocumentSnapshot.of("a.kt", "one", 0))
    history.record(DocumentSnapshot.of("a.kt", "two", 1))
    eq("history undo", "one", history.undo()?.text)
    eq("history redo", "two", history.redo()?.text)
    check("history diff", history.diffBetween(0, 1)?.added == 1)
    val clean = ThreeWayMerge.merge("a\nb\nc", "a\nB\nc", "a\nb\nC")
    check("merge clean", clean.isClean && clean.text == "a\nB\nC")
    val conflict = ThreeWayMerge.merge("a\nb\nc", "a\nours\nc", "a\ntheirs\nc")
    check("merge conflict", !conflict.isClean && conflict.text.contains("<<<<<<<"))
    check("fingerprint stable", SnapshotFingerprint.hash("abc") == SnapshotFingerprint.hash("abc"))
    check("fingerprint differs", SnapshotFingerprint.hash("abc") != SnapshotFingerprint.hash("abd"))
}

private fun testDiagnosticsAndTools() {
    val source = "class Greeter {\n    fun greet() {\n        println(\"hi\") // TODO fix\n    }\n}"
    val diagnostics = kotlinSpec.diagnose(source)
    check("diagnostics debug print", diagnostics.any { it.code == "style.debug-print" })
    check("diagnostics todo", diagnostics.any { it.code == "style.todo-comment" })
    check("diagnostics final newline", diagnostics.any { it.code == "style.missing-final-newline" })
    val suppressed = kotlinSpec.diagnose("val x = 1; // rota-suppress style.todo-comment\n// TODO later\n")
    check("suppression works", suppressed.none { it.code == "style.todo-comment" && it.range.start < 20 })
    val report = DiagnosticReport.countBySeverity(diagnostics)
    check("diagnostic report counts", report.values.sum() == diagnostics.size)
    val root = kotlinSpec.parseCst("class A {\n    fun go() {\n        return\n    }\n}\n").root
    val matches = TreeQuery.find(root, "(block) @body")
    check("tree query captures", matches.isNotEmpty() && matches.all { "body" in it.captures })
    val reindented = Reindenter(kotlinSpec).reindent("class A {\nfun go() {\nreturn\n}\n}\n")
    check("reindent indents body", reindented.contains("\n    fun go()"))
    check("reindent idempotent", Reindenter(kotlinSpec).isFormatted(reindented))
    val metrics = MetricsEngine.measure(kotlinSpec, "class A {\n    // note\n    fun go() = if (true) 1 else 2\n}\n")
    check("metrics lines", metrics.lines >= 4 && metrics.tokens > 0)
    check("metrics complexity", metrics.estimatedComplexity >= 2)
    check("registry by id", languageRegistry.byId("kotlin")?.id == "kotlin")
    check("registry by filename", languageRegistry.forFileName("Main.kt")?.id == "kotlin")
    check("registry shebang", languageRegistry.sniffShebang("#!/usr/bin/env python3")?.id == "python")
    check("registry detect json", languageRegistry.detect("data", "{\"a\": 1}")?.id == "json")
    check("registry validates", languageRegistry.validateAll().isEmpty())
    check("registry summary", languageRegistry.summary().contains("kotlin"))
}

private fun testSemanticAndJournal() {
    val source = "class Greeter {\n    val unused = 1\n    fun greet() = Greeter::class\n}\n"
    val result = kotlinSpec.analyzeSemantics(source)
    check("semantic declarations", result.declarations.any { it.name == "Greeter" })
    check(
        "semantic unused diagnostic",
        result.diagnostics.any { it.code == "semantic.unused-declaration" },
    )
    val analyzer = SemanticAnalyzer(kotlinSpec)
    check("semantic hover", analyzer.hover(source, source.indexOf("Greeter")) != null)
    check("semantic rename ranges", analyzer.renameRanges(source, source.indexOf("Greeter")).isNotEmpty())
    val journal = SnapshotJournal()
    journal.seed(mapOf(DocumentId("A.kt") to DocumentSnapshot.of("A.kt", "val a = 1\n")))
    journal.checkpoint("start")
    journal.recordReplacement(DocumentId("A.kt"), "val a = 2\n", "bump")
    eq("journal current", "val a = 2\n", journal.currentSnapshots().getValue(DocumentId("A.kt")).text)
    eq(
        "journal replay",
        "val a = 2\n",
        journal.replayFrom("start").getValue(DocumentId("A.kt")).text,
    )
    journal.restore("start")
    eq("journal restore", "val a = 1\n", journal.currentSnapshots().getValue(DocumentId("A.kt")).text)
    check("journal summary", journal.summary().contains("journal:"))
}

private fun testExpressions() {
    val result = ExpressionParser.parse(kotlinSpec, "1 + 2 * 3")
    check("expression parses", result.isSuccess)
    eq("expression precedence", 7.0, ExpressionEvaluator.evaluate(result.expr ?: error("no expr")))
    val grouped = ExpressionParser.parse(kotlinSpec, "(1 + 2) * x")
    eq(
        "expression variable",
        12.0,
        ExpressionEvaluator.evaluate(grouped.expr ?: error("no expr"), mapOf("x" to 4.0)),
    )
    val conditional = ExpressionParser.parse(kotlinSpec, "ready ? \"yes\" : \"no\"")
    eq(
        "expression conditional",
        "yes",
        ExpressionEvaluator.evaluate(conditional.expr ?: error("no expr"), mapOf("ready" to true)),
    )
    val call = ExpressionParser.parse(kotlinSpec, "max(1, 9, 3) + len(\"abcd\")")
    eq("expression call", 13.0, ExpressionEvaluator.evaluate(call.expr ?: error("no expr")))
    val folded = ExpressionEvaluator.fold(
        ExpressionParser.parse(kotlinSpec, "2 * 3 + x").expr ?: error("no expr"),
    )
    check("expression fold", ExpressionEvaluator.render(folded).contains("6"))
    check(
        "expression free names",
        ExpressionEvaluator.freeNames(folded) == setOf("x"),
    )
    val broken = ExpressionParser.parse(kotlinSpec, "1 +")
    check("expression error reported", broken.errors.isNotEmpty())
    val list = ExpressionParser.parse(kotlinSpec, "[1, 2, 3][1]")
    eq("expression index", 2.0, ExpressionEvaluator.evaluate(list.expr ?: error("no expr")))
}

private fun checkLanguage(spec: LanguageSpec, grammar: Grammar) {
    check(spec.id + " spec valid", spec.validate().isEmpty())
    val lex = spec.tokenize(spec.assistance.sample)
    check(spec.id + " sample tokenizes", lex.tokens.isNotEmpty())
    check(spec.id + " sample no lex errors", lex.diagnostics.none { it.severity == Severity.ERROR })
    check(spec.id + " outline", spec.outline(spec.assistance.sample).isNotEmpty())
    check(spec.id + " grammar valid", grammar.validate().isEmpty())
    check(spec.id + " grammar first sets", grammar.firstSets().isNotEmpty())
    val expanded = spec.assistance.snippets.map { it.expand(mapOf(1 to "value", 2 to "other")) }
    check(spec.id + " snippets expand", expanded.none { it.contains("$1") })
    val diagnostics = spec.diagnose(spec.assistance.sample + "\n")
    check(spec.id + " sample no error diagnostics", diagnostics.none { it.severity == Severity.ERROR })
    val parsed = spec.parseCst(spec.assistance.sample)
    check(spec.id + " cst builds", parsed.root.nodeCount > 0)
}

private fun testLanguageCatalog() {
    checkLanguage(kotlinSpec, kotlinGrammar())
    checkLanguage(javaSpec, javaGrammar())
    checkLanguage(scalaSpec, scalaGrammar())
    checkLanguage(groovySpec, groovyGrammar())
    checkLanguage(cSpec, cGrammar())
    checkLanguage(cppSpec, cppGrammar())
    checkLanguage(csharpSpec, csharpGrammar())
    checkLanguage(goSpec, goGrammar())
    checkLanguage(rustSpec, rustGrammar())
    checkLanguage(swiftSpec, swiftGrammar())
    checkLanguage(objectivecSpec, objectivecGrammar())
    checkLanguage(pythonSpec, pythonGrammar())
    checkLanguage(rubySpec, rubyGrammar())
    checkLanguage(phpSpec, phpGrammar())
    checkLanguage(javascriptSpec, javascriptGrammar())
    checkLanguage(typescriptSpec, typescriptGrammar())
    checkLanguage(dartSpec, dartGrammar())
    checkLanguage(luaSpec, luaGrammar())
    checkLanguage(perlSpec, perlGrammar())
    checkLanguage(rSpec, rGrammar())
    checkLanguage(juliaSpec, juliaGrammar())
    checkLanguage(haskellSpec, haskellGrammar())
    checkLanguage(erlangSpec, erlangGrammar())
    checkLanguage(elixirSpec, elixirGrammar())
    checkLanguage(clojureSpec, clojureGrammar())
    checkLanguage(fsharpSpec, fsharpGrammar())
    checkLanguage(visualbasicSpec, visualbasicGrammar())
    checkLanguage(pascalSpec, pascalGrammar())
    checkLanguage(fortranSpec, fortranGrammar())
    checkLanguage(adaSpec, adaGrammar())
    checkLanguage(zigSpec, zigGrammar())
    checkLanguage(nimSpec, nimGrammar())
    checkLanguage(crystalSpec, crystalGrammar())
    checkLanguage(bashSpec, bashGrammar())
    checkLanguage(powershellSpec, powershellGrammar())
    checkLanguage(soliditySpec, solidityGrammar())
    checkLanguage(assemblySpec, assemblyGrammar())
    checkLanguage(vimscriptSpec, vimscriptGrammar())
    checkLanguage(lispSpec, lispGrammar())
    checkLanguage(schemeSpec, schemeGrammar())
    checkLanguage(ocamlSpec, ocamlGrammar())
    checkLanguage(dlangSpec, dlangGrammar())
    checkLanguage(gleamSpec, gleamGrammar())
    checkLanguage(odinSpec, odinGrammar())
    checkLanguage(jsonSpec, jsonGrammar())
    checkLanguage(yamlSpec, yamlGrammar())
    checkLanguage(tomlSpec, tomlGrammar())
    checkLanguage(xmlSpec, xmlGrammar())
    checkLanguage(htmlSpec, htmlGrammar())
    checkLanguage(cssSpec, cssGrammar())
    checkLanguage(scssSpec, scssGrammar())
    checkLanguage(markdownSpec, markdownGrammar())
    checkLanguage(csvSpec, csvGrammar())
    checkLanguage(iniSpec, iniGrammar())
    checkLanguage(propertiesSpec, propertiesGrammar())
    checkLanguage(dockerfileSpec, dockerfileGrammar())
    checkLanguage(makefileSpec, makefileGrammar())
    checkLanguage(cmakeSpec, cmakeGrammar())
    checkLanguage(gradleSpec, gradleGrammar())
    checkLanguage(sqlSpec, sqlGrammar())
    checkLanguage(graphqlSpec, graphqlGrammar())
    checkLanguage(protobufSpec, protobufGrammar())
    checkLanguage(latexSpec, latexGrammar())
    checkLanguage(regexSpec, regexGrammar())
    checkLanguage(gitignoreSpec, gitignoreGrammar())
    checkLanguage(envfileSpec, envfileGrammar())
    checkLanguage(nginxSpec, nginxGrammar())
    checkLanguage(systemdSpec, systemdGrammar())
    eq("catalog language count", 68, allLanguageSpecs.size)
    check("catalog grammars", allLanguageGrammars().size == 68)
    check("catalog grammars valid", allLanguageGrammars().values.all { it.validate().isEmpty() })
}

public fun main() {
    testLexer()
    testCstAndOutline()
    testIncremental()
    testGrammar()
    testSnapshotTools()
    testDiagnosticsAndTools()
    testSemanticAndJournal()
    testExpressions()
    testLanguageCatalog()
    println("parser expansion: $checks checks, $failures failures")
    if (failures > 0) exitProcess(1)
}
