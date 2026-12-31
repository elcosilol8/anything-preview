package dev.rotalexdev.anything.preview.laned

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.AnalyzerRegistry
import dev.rotalexdev.anything.preview.analysis.CollectingDiagnosticSink
import dev.rotalexdev.anything.preview.analysis.Diagnostic
import dev.rotalexdev.anything.preview.analysis.FilteringDiagnosticSink
import dev.rotalexdev.anything.preview.analysis.LambdaAnalyzer
import dev.rotalexdev.anything.preview.analysis.QuickFix
import dev.rotalexdev.anything.preview.analysis.Severity
import dev.rotalexdev.anything.preview.analysis.SourceSpan
import dev.rotalexdev.anything.preview.analysis.TextEdit
import dev.rotalexdev.anything.preview.analysis.applyQuickFix
import dev.rotalexdev.anything.preview.analysis.defaultAnalyzers
import dev.rotalexdev.anything.preview.dsl.previewProject
import dev.rotalexdev.anything.preview.dsl.vfsFile
import dev.rotalexdev.anything.preview.tasks.CancellationToken
import dev.rotalexdev.anything.preview.tasks.ContentHash
import dev.rotalexdev.anything.preview.tasks.FileTaskCache
import dev.rotalexdev.anything.preview.tasks.InMemoryTaskCache
import dev.rotalexdev.anything.preview.tasks.Sha256
import dev.rotalexdev.anything.preview.tasks.TaskExecutor
import dev.rotalexdev.anything.preview.tasks.TaskGraph
import dev.rotalexdev.anything.preview.tasks.TaskGraphException
import dev.rotalexdev.anything.preview.tasks.TaskId
import dev.rotalexdev.anything.preview.tasks.TaskOutputs
import dev.rotalexdev.anything.preview.tasks.TaskStatus
import dev.rotalexdev.anything.preview.tasks.taskGraph
import dev.rotalexdev.anything.preview.vfs.GlobPattern
import dev.rotalexdev.anything.preview.vfs.InMemoryVfs
import dev.rotalexdev.anything.preview.vfs.OverlayVfs
import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VfsEvent
import java.io.File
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

private fun assertEquals(expected: Any?, actual: Any?, what: String = "") {
    if (expected != actual) {
        throw AssertionError("$what expected=<$expected> actual=<$actual>")
    }
}

private fun assertTrue(condition: Boolean, what: String) {
    if (!condition) throw AssertionError("expected true: $what")
}

private inline fun <reified T : Throwable> assertThrows(what: String, block: () -> Unit): T {
    try {
        block()
    } catch (failure: Throwable) {
        if (failure is T) return failure
        throw AssertionError("$what: expected ${T::class.simpleName}, got $failure")
    }
    throw AssertionError("$what: expected ${T::class.simpleName}, nothing thrown")
}

public fun main() {
    hashTests()
    taskGraphTests()
    executorTests()
    vfsTests()
    analysisTests()
    dslTests()
    println("LaneDTests: $passed passed, $failed failed")
    if (failed > 0) {
        failures.forEach { println("  FAILED: $it") }
        exitProcess(1)
    }
}

private fun hashTests() {
    test("sha256 known vectors") {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            ContentHash.of("").hex,
            "empty",
        )
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            ContentHash.of("abc").hex,
            "abc",
        )
        // 56-byte message exercises the two-block padding path.
        assertEquals(
            "248d6a61d20638b8e5c026930c3e6039a33ce45964ff2167f6ecedd419db06c1",
            ContentHash.of("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq").hex,
            "56 bytes",
        )
    }
    test("sha256 streaming equals one-shot") {
        val data = ByteArray(10_000) { (it * 31 % 251).toByte() }
        val streamed = Sha256()
        var offset = 0
        while (offset < data.size) {
            val take = minOf(63, data.size - offset)
            streamed.update(data, offset, take)
            offset += take
        }
        assertEquals(ContentHash.of(data).hex, streamed.hexDigest(), "streamed")
    }
    test("ofParts framing is unambiguous") {
        assertTrue(ContentHash.ofParts("ab", "c") != ContentHash.ofParts("a", "bc"), "framing")
        assertEquals(ContentHash.ofParts("a", "b"), ContentHash.ofParts("a", "b"), "stable")
    }
}

private fun taskGraphTests() {
    test("graph validation: duplicate, unknown dep, cycle") {
        assertThrows<TaskGraphException>("duplicate") {
            taskGraph {
                task("a") { action { TaskOutputs.EMPTY } }
                task("a") { action { TaskOutputs.EMPTY } }
            }
        }
        assertThrows<TaskGraphException>("unknown") {
            taskGraph {
                task("a") {
                    dependsOn("ghost")
                    action { TaskOutputs.EMPTY }
                }
            }
        }
        val cycle =
            assertThrows<TaskGraphException>("cycle") {
                taskGraph {
                    task("a") {
                        dependsOn("b")
                        action { TaskOutputs.EMPTY }
                    }
                    task("b") {
                        dependsOn("a")
                        action { TaskOutputs.EMPTY }
                    }
                }
            }
        assertTrue("a -> b -> a" in cycle.message!!, "cycle path in message: ${cycle.message}")
    }
    test("levels and closure") {
        val graph =
            taskGraph {
                task("parse") { action { TaskOutputs.EMPTY } }
                task("lint") {
                    dependsOn("parse")
                    action { TaskOutputs.EMPTY }
                }
                task("render") {
                    dependsOn("parse")
                    action { TaskOutputs.EMPTY }
                }
                task("bundle") {
                    dependsOn("lint", "render")
                    action { TaskOutputs.EMPTY }
                }
                task("unrelated") { action { TaskOutputs.EMPTY } }
            }
        val levels = graph.levels(setOf(TaskId("bundle"))).map { level -> level.map { it.id.value } }
        assertEquals(listOf(listOf("parse"), listOf("lint", "render"), listOf("bundle")), levels)
        assertEquals(
            setOf(TaskId("lint"), TaskId("render"), TaskId("bundle")),
            graph.transitiveDependents(TaskId("parse")),
        )
    }
}

private fun executorTests() {
    test("incremental: second run is fully cached") {
        var parseRuns = 0
        var renderRuns = 0
        val source = arrayOf("<a/>")
        fun buildGraph(): TaskGraph = taskGraph {
            task("parse") {
                inputs { file("/ui.xml") { source[0].encodeToByteArray() } }
                action { ctx ->
                    parseRuns++
                    TaskOutputs.of("model" to ctx.fileBytes("/ui.xml")!!.decodeToString())
                }
            }
            task("render") {
                dependsOn("parse")
                action { ctx ->
                    renderRuns++
                    TaskOutputs.of("html" to ctx.dependency("parse").text("model")!!)
                }
            }
        }
        val executor = TaskExecutor(InMemoryTaskCache())
        val first = executor.run(buildGraph())
        assertTrue(first.succeeded, "first run: ${first.summary()}")
        assertEquals(1, parseRuns)
        assertEquals(1, renderRuns)
        val second = executor.run(buildGraph())
        assertEquals(listOf(TaskId("parse"), TaskId("render")), second.idsWith(TaskStatus.CACHED))
        assertEquals(1, parseRuns, "parse not re-run")
        source[0] = "<b/>"
        val third = executor.run(buildGraph())
        assertEquals(listOf(TaskId("parse"), TaskId("render")), third.idsWith(TaskStatus.EXECUTED))
        assertEquals("<b/>", third.outputs(TaskId("render")).text("html"))
    }
    test("early cutoff: identical dependency output keeps dependents cached") {
        var downstreamRuns = 0
        val noisy = arrayOf("v1")
        fun buildGraph(): TaskGraph = taskGraph {
            task("normalize") {
                inputs { value("raw", noisy[0]) }
                action { TaskOutputs.of("out" to "constant") }
            }
            task("downstream") {
                dependsOn("normalize")
                action {
                    downstreamRuns++
                    TaskOutputs.EMPTY
                }
            }
        }
        val executor = TaskExecutor(InMemoryTaskCache())
        executor.run(buildGraph())
        noisy[0] = "v2"
        val second = executor.run(buildGraph())
        assertEquals(TaskStatus.EXECUTED, second.result(TaskId("normalize")).status)
        assertEquals(TaskStatus.CACHED, second.result(TaskId("downstream")).status)
        assertEquals(1, downstreamRuns)
    }
    test("version bump and force invalidate") {
        var runs = 0
        fun buildGraph(version: Int): TaskGraph = taskGraph {
            task("t") {
                this.version = version
                action {
                    runs++
                    TaskOutputs.EMPTY
                }
            }
        }
        val executor = TaskExecutor(InMemoryTaskCache())
        executor.run(buildGraph(1))
        executor.run(buildGraph(1))
        assertEquals(1, runs)
        executor.run(buildGraph(2))
        assertEquals(2, runs, "version bump re-runs")
        executor.run(buildGraph(2), force = setOf(TaskId("t")))
        assertEquals(3, runs, "force re-runs")
    }
    test("failure skips dependents, not unrelated branches, and is not cached") {
        var shouldFail = true
        fun buildGraph(): TaskGraph = taskGraph {
            task("bad") {
                action {
                    if (shouldFail) error("boom")
                    TaskOutputs.EMPTY
                }
            }
            task("child") {
                dependsOn("bad")
                action { TaskOutputs.EMPTY }
            }
            task("independent") { action { TaskOutputs.EMPTY } }
        }
        val executor = TaskExecutor(InMemoryTaskCache())
        val first = executor.run(buildGraph())
        assertEquals(TaskStatus.FAILED, first.result(TaskId("bad")).status)
        assertEquals(TaskStatus.SKIPPED_DEPENDENCY_FAILED, first.result(TaskId("child")).status)
        assertEquals(TaskStatus.EXECUTED, first.result(TaskId("independent")).status)
        shouldFail = false
        val second = executor.run(buildGraph())
        assertTrue(second.succeeded, "recovery run: ${second.summary()}")
        assertEquals(TaskStatus.CACHED, second.result(TaskId("independent")).status)
    }
    test("cancellation") {
        val token = CancellationToken()
        val graph =
            taskGraph {
                task("first") {
                    action {
                        token.cancel()
                        TaskOutputs.EMPTY
                    }
                }
                task("second") {
                    dependsOn("first")
                    action { TaskOutputs.EMPTY }
                }
            }
        val result = TaskExecutor(InMemoryTaskCache()).run(graph, cancellation = token)
        assertEquals(TaskStatus.SKIPPED_CANCELLED, result.result(TaskId("second")).status)
    }
    test("parallel levels produce same results") {
        val graph =
            taskGraph {
                for (index in 0 until 8) {
                    task("leaf-$index") {
                        inputs { value("n", index) }
                        action { ctx -> TaskOutputs.of("out" to ctx.valueText("n")) }
                    }
                }
                task("join") {
                    dependsOn(*(0 until 8).map { "leaf-$it" }.toTypedArray())
                    action { ctx ->
                        val joined =
                            (0 until 8).joinToString(",") { ctx.dependency("leaf-$it").text("out")!! }
                        TaskOutputs.of("joined" to joined)
                    }
                }
            }
        val result = TaskExecutor(InMemoryTaskCache(), parallelism = 4).run(graph)
        assertTrue(result.succeeded, result.summary())
        assertEquals("0,1,2,3,4,5,6,7", result.outputs(TaskId("join")).text("joined"))
    }
    test("file cache survives a new executor and ignores corruption") {
        val directory = File(System.getProperty("java.io.tmpdir"), "anything-preview-test-${System.nanoTime()}")
        try {
            var runs = 0
            fun buildGraph(): TaskGraph = taskGraph {
                task("t") {
                    inputs { value("v", "1") }
                    action {
                        runs++
                        TaskOutputs.of("out" to "hello")
                    }
                }
            }
            TaskExecutor(FileTaskCache(directory)).run(buildGraph())
            val second = TaskExecutor(FileTaskCache(directory)).run(buildGraph())
            assertEquals(TaskStatus.CACHED, second.result(TaskId("t")).status)
            assertEquals("hello", second.outputs(TaskId("t")).text("out"))
            assertEquals(1, runs)
            directory.listFiles()?.forEach { it.writeBytes(byteArrayOf(1, 2, 3)) }
            val third = TaskExecutor(FileTaskCache(directory)).run(buildGraph())
            assertEquals(TaskStatus.EXECUTED, third.result(TaskId("t")).status)
            assertEquals(2, runs)
        } finally {
            directory.deleteRecursively()
        }
    }
    test("missing file input hashes distinctly from present file") {
        var present: ByteArray? = null
        fun buildGraph(): TaskGraph = taskGraph {
            task("t") {
                inputs { file("/maybe.xml") { present } }
                action { TaskOutputs.EMPTY }
            }
        }
        val executor = TaskExecutor(InMemoryTaskCache())
        executor.run(buildGraph())
        present = ByteArray(0)
        val second = executor.run(buildGraph())
        assertEquals(TaskStatus.EXECUTED, second.result(TaskId("t")).status)
    }
}

private fun vfsTests() {
    test("vpath normalization") {
        assertEquals("/ui/main.xml", VPath.of("ui//./main.xml").value)
        assertEquals("/main.xml", VPath.of("/ui/../main.xml").value)
        assertEquals("/", VPath.of("/../../").value)
        assertEquals("/ui/main.xml", VPath.of("/ui").resolve("main.xml").value)
        assertEquals("/other.xml", VPath.of("/ui").resolve("../other.xml").value)
        assertEquals("xml", VPath.of("/ui/main.xml").extension)
        assertTrue(VPath.of("/ui").isAncestorOf(VPath.of("/ui/main.xml")), "ancestor")
        assertTrue(!VPath.of("/ui2").isAncestorOf(VPath.of("/ui/main.xml")), "prefix is not ancestor")
    }
    test("in-memory CRUD, events, no-op write") {
        val vfs = InMemoryVfs()
        val events = ArrayList<VfsEvent>()
        val subscription = vfs.watch { events.add(it) }
        vfs.writeText(VPath.of("/ui/main.xml"), "<a/>")
        vfs.writeText(VPath.of("/ui/main.xml"), "<a/>") // identical: no event
        vfs.writeText(VPath.of("/ui/main.xml"), "<b/>")
        assertEquals("<b/>", vfs.readText(VPath.of("/ui/main.xml")))
        assertEquals(
            listOf("Created", "Created", "Modified"),
            events.map { it::class.simpleName },
            "dir created, file created, modified",
        )
        assertTrue(events.zipWithNext().all { (a, b) -> b.seq > a.seq }, "seq increases")
        assertEquals(events.drop(1), vfs.eventsSince(events[0].seq))
        subscription.close()
        vfs.writeText(VPath.of("/ui/main.xml"), "<c/>")
        assertEquals(3, events.size, "unsubscribed listener receives nothing")
        assertTrue(vfs.delete(VPath.of("/ui")), "delete subtree")
        assertTrue(!vfs.exists(VPath.of("/ui/main.xml")), "child gone")
        assertTrue(!vfs.delete(VPath.of("/ui")), "second delete is false")
    }
    test("move, list, walk, glob") {
        val vfs = InMemoryVfs()
        vfs.writeText(VPath.of("/ui/main.xml"), "1")
        vfs.writeText(VPath.of("/ui/detail.xml"), "2")
        vfs.writeText(VPath.of("/res/values/strings.xml"), "3")
        vfs.writeText(VPath.of("/res/drawable/icon.png"), "4")
        assertEquals(
            listOf("detail.xml", "main.xml"),
            vfs.list(VPath.of("/ui")).map { it.path.name },
        )
        assertEquals(
            listOf("/res/values/strings.xml", "/ui/detail.xml", "/ui/main.xml"),
            vfs.glob("**/*.xml").map { it.path.value },
        )
        assertEquals(
            listOf("/ui/detail.xml", "/ui/main.xml"),
            vfs.glob("/ui/*.xml").map { it.path.value },
        )
        assertTrue(GlobPattern("/res/**/strings.xml").matches(VPath.of("/res/values/strings.xml")), "**")
        assertTrue(!GlobPattern("/res/*.xml").matches(VPath.of("/res/values/strings.xml")), "* is one segment")
        vfs.move(VPath.of("/ui"), VPath.of("/screens"))
        assertEquals("1", vfs.readText(VPath.of("/screens/main.xml")))
        assertTrue(!vfs.exists(VPath.of("/ui/main.xml")), "old path gone")
    }
    test("snapshot diff") {
        val vfs = InMemoryVfs()
        vfs.writeText(VPath.of("/a.txt"), "a")
        vfs.writeText(VPath.of("/b.txt"), "b")
        val before = vfs.snapshot()
        vfs.writeText(VPath.of("/a.txt"), "a2")
        vfs.writeText(VPath.of("/c.txt"), "c")
        vfs.delete(VPath.of("/b.txt"))
        val diff = before.diff(vfs.snapshot())
        assertEquals(listOf(VPath.of("/c.txt")), diff.added)
        assertEquals(listOf(VPath.of("/b.txt")), diff.removed)
        assertEquals(listOf(VPath.of("/a.txt")), diff.modified)
    }
    test("batch coalesces events for batch watchers") {
        val vfs = InMemoryVfs()
        val coalesced = ArrayList<VfsEvent>()
        vfs.batchWatch { coalesced.add(it) }
        vfs.batch { fs ->
            fs.writeText(VPath.of("/a.txt"), "1")
            fs.writeText(VPath.of("/a.txt"), "2")
            fs.writeText(VPath.of("/gone.txt"), "x")
            fs.delete(VPath.of("/gone.txt"))
        }
        assertEquals(1, coalesced.size, "only /a.txt Created survives: $coalesced")
        assertTrue(coalesced[0] is VfsEvent.Created, "created+modified coalesces to Created")
    }
    test("overlay: write, whiteout delete, changed paths, reset") {
        val base = InMemoryVfs()
        base.writeText(VPath.of("/ui/main.xml"), "base")
        base.writeText(VPath.of("/ui/keep.xml"), "keep")
        val overlay = OverlayVfs(base)
        overlay.writeText(VPath.of("/ui/main.xml"), "edited")
        overlay.writeText(VPath.of("/ui/new.xml"), "new")
        assertTrue(overlay.delete(VPath.of("/ui/keep.xml")), "delete base file")
        assertEquals("edited", overlay.readText(VPath.of("/ui/main.xml")))
        assertEquals(null, overlay.readText(VPath.of("/ui/keep.xml")))
        assertEquals("base", base.readText(VPath.of("/ui/main.xml")), "base untouched")
        assertEquals(
            listOf("/ui/keep.xml", "/ui/main.xml", "/ui/new.xml"),
            overlay.changedPaths().map { it.value },
        )
        overlay.reset()
        assertEquals("base", overlay.readText(VPath.of("/ui/main.xml")))
        assertEquals("keep", overlay.readText(VPath.of("/ui/keep.xml")))
        assertTrue(overlay.changedPaths().isEmpty(), "reset clears changes")
    }
    test("throwing listener does not break writes") {
        val vfs = InMemoryVfs()
        vfs.watch { error("listener boom") }
        val received = ArrayList<VfsEvent>()
        vfs.watch { received.add(it) }
        vfs.writeText(VPath.of("/a.txt"), "a")
        assertEquals(1, received.size)
        assertEquals("a", vfs.readText(VPath.of("/a.txt")))
    }
}

private fun analysisTests() {
    test("span line/column computation") {
        val text = "one\ntwo three\nfour"
        val span = SourceSpan.of("/a.txt", text, 4, 7)
        assertEquals(2, span.startLine)
        assertEquals(1, span.startColumn)
        assertEquals(2, span.endLine)
        assertEquals(4, span.endColumn)
    }
    test("collecting sink dedupes, sorts, summarizes") {
        val sink = CollectingDiagnosticSink()
        val diagnostic =
            Diagnostic("X", Severity.ERROR, "bad", SourceSpan.file("/b.txt"))
        sink.report(diagnostic)
        sink.report(diagnostic)
        sink.report(Diagnostic("Y", Severity.WARNING, "meh", SourceSpan.file("/a.txt")))
        assertEquals(2, sink.diagnostics().size)
        assertEquals("/a.txt", sink.diagnostics()[0].span.path, "sorted by path")
        assertTrue(sink.hasErrors, "has errors")
        assertTrue(sink.failsAt(Severity.WARNING), "fails at warning")
        assertEquals("1 error, 1 warning", sink.summary())
    }
    test("filtering sink") {
        val collecting = CollectingDiagnosticSink()
        val filtering = FilteringDiagnosticSink(collecting, Severity.WARNING, setOf("SUPPRESSED"))
        filtering.report(Diagnostic("A", Severity.HINT, "hint", SourceSpan.file("/a")))
        filtering.report(Diagnostic("SUPPRESSED", Severity.ERROR, "no", SourceSpan.file("/a")))
        filtering.report(Diagnostic("B", Severity.ERROR, "yes", SourceSpan.file("/a")))
        assertEquals(listOf("B"), collecting.diagnostics().map { it.code })
    }
    test("builtin analyzers + quick fix") {
        val registry = AnalyzerRegistry()
        defaultAnalyzers().forEach { registry.register(it) }
        val text = "val x = 1   \n// TODO fix later\n"
        val result = registry.run(listOf(AnalysisFile("/Main.kt", text.encodeToByteArray())))
        val codes = result.diagnostics.map { it.code }
        assertTrue("TRAILING_WHITESPACE" in codes, "trailing ws: $codes")
        assertTrue("TODO_MARKER" in codes, "todo: $codes")
        val fix =
            result.diagnostics.first { it.code == "TRAILING_WHITESPACE" }.quickFix!!
        assertEquals("val x = 1\n// TODO fix later\n", applyQuickFix(text, fix))
    }
    test("analyzer failure becomes diagnostic, run continues") {
        val registry = AnalyzerRegistry()
        registry.register(
            LambdaAnalyzer("broken") { _, _ -> error("kaboom") },
        )
        registry.register(
            LambdaAnalyzer("fine") { file, context ->
                context.sink.report(
                    Diagnostic("OK", Severity.INFO, "seen", SourceSpan.file(file.path)),
                )
            },
        )
        val result =
            registry.run(listOf(AnalysisFile("/a.txt", "hi".encodeToByteArray())))
        assertEquals(1, result.analyzerFailures)
        assertEquals(
            listOf("ANALYZER_INTERNAL_ERROR", "OK"),
            result.diagnostics.map { it.code }.sorted(),
        )
        assertEquals("broken", result.diagnostics.first { it.code == "ANALYZER_INTERNAL_ERROR" }.source)
    }
    test("incremental cache: unchanged file not re-analyzed") {
        var runs = 0
        val registry = AnalyzerRegistry()
        registry.register(
            LambdaAnalyzer("counter") { _, _ -> runs++ },
        )
        val file = AnalysisFile("/a.txt", "same".encodeToByteArray())
        registry.run(listOf(file))
        val second = registry.run(listOf(file))
        assertEquals(1, runs)
        assertEquals(1, second.filesFromCache)
        registry.run(listOf(AnalysisFile("/a.txt", "changed".encodeToByteArray())))
        assertEquals(2, runs, "content change re-analyzes")
    }
    test("quick fix overlap rejected") {
        val span = SourceSpan.of("/a", "abcdef", 0, 3)
        val fix = QuickFix("bad", listOf(TextEdit(span, "x"), TextEdit(span, "y")))
        assertThrows<IllegalArgumentException>("overlap") { applyQuickFix("abcdef", fix) }
    }
}

private fun dslTests() {
    test("previewProject ties vfs + analyzers + tasks") {
        val project =
            previewProject {
                files {
                    file("/ui/main.xml", "<LinearLayout>   \n</LinearLayout>")
                    file("/ui/detail.xml", "<FrameLayout/>")
                }
                analyzers { defaults() }
                tasks {
                    task("parse") {
                        inputs { vfsFile(projectVfs, "/ui/main.xml") }
                        action { ctx ->
                            TaskOutputs.of(
                                "model" to ctx.fileBytes("/ui/main.xml")!!.decodeToString(),
                            )
                        }
                    }
                }
            }
        val report = project.analyze()
        assertTrue(
            report.diagnostics.any { it.code == "TRAILING_WHITESPACE" },
            "analysis over vfs: ${report.diagnostics}",
        )
        val executor = TaskExecutor(InMemoryTaskCache())
        val first = executor.run(project.taskGraph)
        assertTrue(first.succeeded, first.summary())
        val second = executor.run(project.taskGraph)
        assertEquals(TaskStatus.CACHED, second.result(TaskId("parse")).status)
        project.vfs.writeText(VPath.of("/ui/main.xml"), "<Changed/>")
        val third = executor.run(project.taskGraph)
        assertEquals(TaskStatus.EXECUTED, third.result(TaskId("parse")).status)
        assertEquals("<Changed/>", third.outputs(TaskId("parse")).text("model"))
    }
}
