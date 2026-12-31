package dev.rotalexdev.anything.preview.platform

/**
 * Self-contained test runner (no test framework, no dependencies).
 *
 * Run:
 *   kotlinc (all .kt files in this directory) -include-runtime -d /tmp/platform.jar
 *   java -jar /tmp/platform.jar
 * Exits non-zero and prints every failure if any check fails.
 */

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
        println("FAIL: $name — expected <$expected> but was <$actual>")
    }
}

private fun throws(name: String, block: () -> Unit) {
    checks++
    try {
        block()
        failures++
        println("FAIL: $name — expected an exception, none thrown")
    } catch (_: IllegalArgumentException) {
        // expected
    }
}

private class FakeClock : NanoClock {
    var nanos: Long = 0
    override fun nowNanos(): Long = nanos
    fun advanceMillis(ms: Long) {
        nanos += ms * 1_000_000
    }
}

private fun testDocument() {
    val doc = DocumentSnapshot.of("a.kt", "fun main() {\n    println(1)\n}\n")
    eq("lineCount", 4, doc.lineCount)
    eq("lineText", "    println(1)", doc.lineText(1))
    eq("positionAt", Position(1, 4), doc.positionAt(17))
    eq("offsetAt", 17, doc.offsetAt(Position(1, 4)))
    eq("offsetAt clamps column", doc.lineEnd(0), doc.offsetAt(Position(0, 999)))
    eq("slice", "main", doc.slice(TextRange(4, 8)))
    eq("wordRangeAt", TextRange(4, 8), doc.wordRangeAt(6))
    eq("prefixAt", "pri", doc.prefixAt(20))
    eq("prefixAt none", "", doc.prefixAt(13))
    check("range overlaps", TextRange(0, 5).overlaps(TextRange(4, 9)))
    check("touching is not overlap", !TextRange(0, 5).overlaps(TextRange(5, 9)))
    eq("range union", TextRange(0, 9), TextRange(0, 5).union(TextRange(4, 9)))
    eq("expandToLines", doc.lineRange(1), doc.expandToLines(TextRange(18, 20)))

    val change = DocumentChange(doc.id, doc.version, TextEdit.replace(TextRange(4, 8), "start"))
    val edited = doc.apply(change)
    eq("apply bumps version", 1L, edited.version)
    eq("apply text", "fun start() {\n    println(1)\n}\n", edited.text)
    throws("stale change rejected") { edited.apply(change) }
    throws("foreign change rejected") {
        doc.apply(DocumentChange(DocumentId("b.kt"), 0, TextEdit.insert(0, "x")))
    }
    throws("invalid range rejected") { TextRange(5, 4) }
}

private fun testIncremental() {
    // Line-based toy parser: root = lines, reparse reports reusable lines.
    val parser = object : IncrementalParser<List<String>> {
        override val id = "lines"
        override fun parse(snapshot: DocumentSnapshot): ParseResult<List<String>> = ParseResult(
            snapshot.id,
            snapshot.version,
            snapshot.text.split("\n"),
            reparsedRange = TextRange(0, snapshot.length),
        )
        override fun reparse(
            previous: ParseResult<List<String>>,
            change: DocumentChange,
            snapshot: DocumentSnapshot,
        ): ParseResult<List<String>> {
            val window = IncrementalSupport.window(snapshot, change)
            return ParseResult(
                snapshot.id,
                snapshot.version,
                snapshot.text.split("\n"),
                reusedNodes = window.reusablePrefixLines + window.reusableSuffixLines,
                reparsedRange = window.range,
            )
        }
    }
    val caching = CachingIncrementalParser(parser)
    val doc = DocumentSnapshot.of("a.txt", "one\ntwo\nthree\nfour")
    val first = caching.parse(doc)
    eq("full parse reuses nothing", 0, first.reusedNodes)
    check("cache hit is same instance", caching.parse(doc) === first)

    val change = DocumentChange(doc.id, 0, TextEdit.replace(TextRange(4, 7), "TWO"))
    val second = caching.applyAndReparse(doc, change)
    eq("incremental root", listOf("one", "TWO", "three", "four"), second.root)
    eq("incremental reused lines", 3, second.reusedNodes)
    eq("incremental reparsed range", TextRange(4, 7), second.reparsedRange)
    eq("cached updated", 1L, caching.cached(doc.id)?.version)

    eq("mapOffset before", 2, IncrementalSupport.mapOffset(2, change))
    eq("mapOffset after", 12, IncrementalSupport.mapOffset(12, change))
    eq("mapOffset inside replaced", null, IncrementalSupport.mapOffset(5, change))
    eq("mapRange after", TextRange(8, 13), IncrementalSupport.mapRange(TextRange(8, 13), change))
    val insert = DocumentChange(doc.id, 0, TextEdit.insert(4, "XX"))
    eq("mapOffset insert bias before", 4, IncrementalSupport.mapOffset(4, insert))
    eq("mapOffset insert bias after", 6, IncrementalSupport.mapOffset(4, insert, biasAfter = true))
}

private fun testWorkspaceEditAndQuickFix() {
    val a = DocumentSnapshot.of("a.kt", "val x = 1\n", version = 3)
    val b = DocumentSnapshot.of("b.kt", "val y = 2\n")
    val docs = mapOf(a.id to a, b.id to b)

    val edit = workspaceEdit {
        edit(a.id, baseVersion = 3) { replace(TextRange(8, 9), "10") }
        edit(b.id) { insert(0, "// header\n") }
        create("c.kt", "// new\n")
    }
    check("edit applicable", edit.validate(docs).isEmpty())
    val applied = edit.applyTo(docs)
    eq("multi-doc edit a", "val x = 10\n", applied.getValue(a.id).text)
    eq("edited version bumps once", 4L, applied.getValue(a.id).version)
    eq("multi-doc edit b", "// header\nval y = 2\n", applied.getValue(b.id).text)
    eq("created file", "// new\n", applied.getValue(DocumentId("c.kt")).text)

    val overlapping = workspaceEdit {
        edit(a.id) {
            replace(TextRange(0, 5), "x")
            replace(TextRange(3, 6), "y")
        }
    }
    check("overlap detected", overlapping.validate(docs).any { "overlapping" in it })
    throws("overlap not applied") { overlapping.applyTo(docs) }

    val stale = WorkspaceEdit.single(a.id, TextEdit.insert(0, "x"), baseVersion = 0)
    check("stale detected", stale.validate(docs).any { "stale" in it })

    val renameDelete = workspaceEdit {
        rename("b.kt", "b2.kt")
        deleteFile("a.kt")
    }
    val renamed = renameDelete.applyTo(docs)
    check("rename+delete", DocumentId("b2.kt") in renamed && a.id !in renamed)

    val merged = WorkspaceEdit.single(a.id, TextEdit.insert(0, "x")) +
        WorkspaceEdit.single(b.id, TextEdit.insert(0, "y"))
    eq("merged touches both", setOf(a.id, b.id), merged.touchedDocuments)

    // Service ordering: preferred first, dedup by id, empty edits dropped.
    val fix = { id: String, title: String, preferred: Boolean, code: String? ->
        quickFix(id, title) {
            isPreferred = preferred
            diagnosticCode = code
            edit { edit(a.id) { insert(0, "// $id\n") } }
        }
    }
    val service = QuickFixService(
        providers = listOf(
            QuickFixProvider { listOf(fix("z", "Zeta", false, "E1"), fix("a", "Alpha", true, "E1")) },
            QuickFixProvider { listOf(fix("a", "Alpha dup", true, "E1"), fix("m", "Mid", false, "E2")) },
            QuickFixProvider { throw IllegalStateException("broken provider") },
        ),
    )
    val context = QuickFixContext(a, TextRange(0, 3))
    eq("fix order + dedup", listOf("a", "m", "z"), service.fixesFor(context).map { it.id })
    val diagnostic = Diagnostic("E1", TextRange(0, 3), Severity.ERROR, "bad")
    eq(
        "fixes for diagnostic",
        listOf("a", "z"),
        service.fixesForDiagnostic(a, diagnostic).map { it.id },
    )
}

private fun testRegistryBudgetsQuarantine() {
    val clock = FakeClock()
    val registry = ExtensionRegistry(clock)
    val point = registry.declarePoint<String>("greeters")
    registry.register(point, ExtensionDescriptor("low", priority = 1), "low")
    registry.register(point, ExtensionDescriptor("high", priority = 10), "high")
    eq("priority order", listOf("high", "low"), registry.extensions(point))
    eq("collect", listOf("HIGH", "LOW"), registry.collect(point) { it.uppercase() })

    // Failure quarantine: 2 consecutive failures -> skipped until cooldown.
    val flaky = registry.declarePoint<() -> String>("flaky")
    var attempts = 0
    registry.register(
        flaky,
        ExtensionDescriptor("bad", budget = ExtensionBudget(maxConsecutiveFailures = 2, quarantineMillis = 1_000)),
    ) {
        attempts++
        throw IllegalStateException("boom $attempts")
    }
    val outcomes = List(4) { registry.invokeAll(flaky) { it() }.single() }
    check("failure contained", outcomes[0] is ExtensionOutcome.Failure)
    check("second failure contained", outcomes[1] is ExtensionOutcome.Failure)
    check("quarantined after threshold", outcomes[2] is ExtensionOutcome.Skipped)
    check("still quarantined", outcomes[3] is ExtensionOutcome.Skipped)
    eq("not called while quarantined", 2, attempts)
    check("isQuarantined", registry.isQuarantined("flaky", "bad"))
    val metrics = registry.metrics("flaky").single()
    eq("metrics failures", 2L, metrics.failures)
    eq("metrics skipped", 2L, metrics.skippedWhileQuarantined)
    eq("metrics health", ExtensionHealth.QUARANTINED, metrics.health)
    eq("metrics last failure", "boom 2", metrics.lastFailureMessage)

    clock.advanceMillis(1_001)
    check("cooldown expiry retries", registry.invokeAll(flaky) { it() }.single() is ExtensionOutcome.Failure)
    eq("called again after cooldown", 3, attempts)
    check("rehabilitate", registry.rehabilitate("flaky", "bad"))
    check("not quarantined after rehabilitate", !registry.isQuarantined("flaky", "bad"))

    // Over-budget quarantine: each call "takes" 100ms against a 10ms budget.
    val slow = registry.declarePoint<() -> String>("slow")
    registry.register(
        slow,
        ExtensionDescriptor(
            "slowpoke",
            budget = ExtensionBudget(maxCallMillis = 10, maxConsecutiveOverBudget = 2, quarantineMillis = 5_000),
        ),
    ) {
        clock.advanceMillis(100)
        "done"
    }
    val first = registry.invokeAll(slow) { it() }.single()
    check(
        "over-budget success still returns value",
        first is ExtensionOutcome.Success && first.overBudget && first.value == "done",
    )
    registry.invokeAll(slow) { it() }
    check("over-budget quarantine", registry.isQuarantined("slow", "slowpoke"))
    eq("over-budget metrics", 2L, registry.metrics("slow").single().overBudgetCalls)

    check("unregister", registry.unregister("greeters", "low"))
    eq("after unregister", listOf("high"), registry.extensions(point))
    eq("invoke unknown id", null, registry.invoke(point, "nope") { it })
}

private fun testCompletion() {
    val doc = DocumentSnapshot.of("a.kt", "pri")
    val context = CompletionContext(doc, offset = 3)
    eq("context prefix", "pri", context.prefix)
    eq("replacement range", TextRange(0, 3), context.replacementRange)

    val engine = CompletionEngine(
        contributors = listOf(
            CompletionContributor {
                listOf(
                    completionItem("println") { kind = CompletionKind.FUNCTION },
                    completionItem("Print") { kind = CompletionKind.CLASS },
                    completionItem("sprint") { kind = CompletionKind.FUNCTION },
                    completionItem("unrelated") { kind = CompletionKind.TEXT },
                    completionItem("println") {
                        kind = CompletionKind.FUNCTION
                        priority = 5
                    },
                )
            },
            CompletionContributor { throw IllegalStateException("broken contributor") },
        ),
    )
    val items = engine.complete(context)
    eq(
        "prefix filter + rank + dedup",
        listOf("println", "Print", "sprint"),
        items.map { it.label },
    )
    eq("dedup kept higher priority copy", 5, items.first().priority)
    eq("limit", 2, engine.complete(context, limit = 2).size)

    val recency = RecencyWeigher()
    val recencyEngine = CompletionEngine(
        contributors = listOf(
            CompletionContributor {
                listOf(completionItem("alpha"), completionItem("alpine"))
            },
        ),
        weighers = listOf(PrefixWeigher, recency),
    )
    val alContext = CompletionContext(DocumentSnapshot.of("b.kt", "al"), offset = 2)
    recency.recordAccepted("alpine")
    eq("recency boosts accepted", "alpine", recencyEngine.complete(alContext).first().label)
}

private fun testIndex() {
    val index = InMemoryIndex()
    val words = object : IndexExtension {
        override val id = "words"
        override fun index(snapshot: DocumentSnapshot): List<IndexEntry> =
            Regex("[A-Za-z_]+").findAll(snapshot.text).map { match ->
                IndexEntry(match.value, snapshot.id, TextRange(match.range.first, match.range.last + 1), kind = "word")
            }.toList()
    }
    val a = DocumentSnapshot.of("a.kt", "fun main() { println(main) }")
    val b = DocumentSnapshot.of("b.kt", "fun helper() { main() }")
    index.index(words, a)
    index.index(words, b)
    eq("exact across docs", 3, index.exact("main").size)
    eq("prefix", setOf("main"), index.prefix("ma").map { it.key }.toSet())
    eq("keysWithPrefix", listOf("main"), index.keysWithPrefix("ma"))
    eq(
        "query algebra",
        2,
        index.query(IndexQueries.exact("main") and IndexQueries.inDocument(a.id)).size,
    )
    eq("or query", 5, index.query(IndexQueries.exact("main") or IndexQueries.exact("fun")).size)
    eq("not query", 0, index.query(IndexQueries.exact("main") and !IndexQueries.ofKind("word")).size)
    check("not stale after index", !index.isStale(words, a))

    // Reindex after edit: stale rows for the old version must disappear.
    val a2 = a.applyEdit(TextEdit.replace(TextRange(4, 8), "start"))
    check("stale after edit", index.isStale(words, a2))
    eq("indexStale runs", 1, index.indexStale(listOf(words), a2).size)
    eq("old symbol gone from a", 1, index.query(IndexQueries.exact("main") and IndexQueries.inDocument(a.id)).size)
    eq("new symbol present", 1, index.exact("start").size)
    eq("stamp version", a2.version, index.stamp("words", a.id)?.documentVersion)

    index.removeDocument(b.id)
    eq("removeDocument", 1, index.exact("main").size)
    index.removeExtension("words")
    eq("removeExtension empties", 0, index.entryCount)
}

private fun testDslPlatform() {
    val clock = FakeClock()
    var indexCalls = 0
    val customPointHolder = arrayOfNulls<ExtensionPoint<String>>(1)
    val platform = platform(clock) {
        parser<List<String>>("lines") {
            priority = 5
            budget { maxCallMillis = 500 }
            parse { snapshot ->
                ParseResult(snapshot.id, snapshot.version, snapshot.text.split("\n"))
            }
            reparse { _, change, snapshot ->
                ParseResult(
                    snapshot.id,
                    snapshot.version,
                    snapshot.text.split("\n"),
                    reusedNodes = 1,
                    reparsedRange = change.range,
                )
            }
        }
        completionContributor("keywords") {
            contribute {
                listOf(
                    completionItem("fun") { kind = CompletionKind.KEYWORD },
                    completionItem("val") { kind = CompletionKind.KEYWORD },
                )
            }
        }
        weigher("prefer-val") {
            weigh { item, _ -> if (item.label == "val") 1_000 else 0 }
        }
        quickFixProvider("fixes") {
            provide { context ->
                listOf(
                    quickFix("shout", "Uppercase word") {
                        diagnosticCode = "lower"
                        isPreferred = true
                        edit {
                            edit(context.snapshot.id, baseVersion = context.snapshot.version) {
                                replace(context.range, context.snapshot.slice(context.range).uppercase())
                            }
                        }
                    },
                )
            }
        }
        indexExtension("decls") {
            indexVersion = 2
            index { snapshot ->
                indexCalls++
                Regex("(?m)^(fun|val)\\s+(\\w+)").findAll(snapshot.text).map { match ->
                    val name = match.groups[2]!!
                    indexEntry(name.value, snapshot.id, TextRange(name.range.first, name.range.last + 1)) {
                        kind = match.groupValues[1]
                        payload("decl", "true")
                    }
                }.toList()
            }
        }
        val point = extensionPoint<String>("custom.greeters")
        customPointHolder[0] = point
        extension(point, "greeter") {
            priority = 3
            budget {
                maxConsecutiveFailures = 1
                quarantineMillis = 60_000
            }
            instance("hello")
        }
    }

    eq("dsl parser ids", listOf("lines"), platform.parserIds())
    val doc = DocumentSnapshot.of("a.kt", "fun main() {}\nval count = 1\n")
    val parsed = platform.parser<List<String>>("lines")!!.parse(doc)
    eq("dsl parser root lines", 3, parsed.root.size)

    val completions = platform.complete(CompletionContext(DocumentSnapshot.of("b.kt", ""), 0))
    eq("dsl weigher wins", listOf("val", "fun"), completions.map { it.label })

    val fixContext = QuickFixContext(
        doc,
        TextRange(4, 8),
        listOf(Diagnostic("lower", TextRange(4, 8), Severity.HINT, "lowercase")),
    )
    val fix = platform.fixesFor(fixContext).single()
    eq("dsl quick fix title", "Uppercase word", fix.title)
    val fixed = fix.edit.applyTo(mapOf(doc.id to doc))
    check("dsl quick fix applies", fixed.getValue(doc.id).text.startsWith("fun MAIN()"))

    val stamps = platform.indexDocument(doc)
    eq("dsl index stamps", 1, stamps.size)
    eq("dsl index extension version", 2, stamps.single().extensionVersion)
    eq("dsl index query", 1, platform.query(IndexQueries.symbol("main", kind = "fun")).size)
    eq("dsl index payload", "true", platform.query(IndexQueries.exact("count")).single().payload["decl"])
    eq("index extension called once", 1, indexCalls)

    val point = customPointHolder[0]!!
    eq("custom extension registered", listOf("hello"), platform.registry.extensions(point))
    eq(
        "custom extension descriptor",
        3,
        platform.registry.descriptors("custom.greeters").single().priority,
    )

    // A failing index extension is contained and keeps previous rows.
    val failing = platform(clock) {
        indexExtension("boom") { index { throw IllegalStateException("index boom") } }
    }
    eq("failing index contained", 0, failing.indexDocument(doc).size)
    eq("failing index metrics", 1L, failing.registry.metrics(PlatformPoints.INDEX_EXTENSIONS.id).single().failures)
}

public fun main() {
    testDocument()
    testIncremental()
    testWorkspaceEditAndQuickFix()
    testRegistryBudgetsQuarantine()
    testCompletion()
    testIndex()
    testDslPlatform()
    println("platform tests: $checks checks, $failures failure(s)")
    if (failures > 0) kotlin.system.exitProcess(1)
    println("ALL PASS")
}
