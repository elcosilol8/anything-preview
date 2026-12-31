package dev.rotalexdev.anything.preview.dsl

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.AnalysisRunResult
import dev.rotalexdev.anything.preview.analysis.Analyzer
import dev.rotalexdev.anything.preview.analysis.AnalyzerRegistry
import dev.rotalexdev.anything.preview.analysis.CollectingDiagnosticSink
import dev.rotalexdev.anything.preview.analysis.LambdaAnalyzer
import dev.rotalexdev.anything.preview.analysis.defaultAnalyzers
import dev.rotalexdev.anything.preview.tasks.TaskGraph
import dev.rotalexdev.anything.preview.tasks.TaskGraphBuilder
import dev.rotalexdev.anything.preview.tasks.TaskInputsBuilder
import dev.rotalexdev.anything.preview.tasks.taskGraph
import dev.rotalexdev.anything.preview.vfs.InMemoryVfs
import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/**
 * Unified Kotlin DSL over APIs 7 (task graph), 9 (VFS) and 10 (analysis):
 *
 * ```
 * val project = previewProject {
 *     files {
 *         file("/ui/main.xml", "<LinearLayout/>")
 *     }
 *     analyzers {
 *         defaults()
 *         analyzer("no-hardcoded-color") { file, context -> /* ... */ }
 *     }
 *     tasks {
 *         task("parse") {
 *             inputs { vfsFile(projectVfs, "/ui/main.xml") } // see below
 *             action { TaskOutputs.of("model" to "...") }
 *         }
 *     }
 * }
 * val report = project.analyze()
 * ```
 *
 * Inside `tasks { }`, [TaskInputsBuilder.vfsFile] without a VFS argument
 * reads from the project VFS being built, so file inputs always hash the
 * current preview contents.
 */
@DslMarker
public annotation class PreviewDsl

/** File input backed by this VFS: re-hashes current contents on every run. */
public fun TaskInputsBuilder.vfsFile(vfs: VirtualFileSystem, path: String) {
    file(path) { requested -> vfs.read(VPath.of(requested)) }
}

@PreviewDsl
public class PreviewFilesBuilder internal constructor(private val vfs: VirtualFileSystem) {
    public fun file(path: String, text: String) {
        vfs.writeText(VPath.of(path), text)
    }

    public fun file(path: String, bytes: ByteArray) {
        vfs.write(VPath.of(path), bytes)
    }

    public fun directory(path: String) {
        vfs.mkdirs(VPath.of(path))
    }
}

@PreviewDsl
public class PreviewAnalyzersBuilder internal constructor(private val registry: AnalyzerRegistry) {
    /** Registers the built-in text analyzers (line length, TODO, …). */
    public fun defaults() {
        defaultAnalyzers().forEach { registry.register(it) }
    }

    public fun analyzer(analyzer: Analyzer) {
        registry.register(analyzer)
    }

    public fun analyzer(
        id: String,
        version: Int = 1,
        supports: (AnalysisFile) -> Boolean = { true },
        body: (AnalysisFile, dev.rotalexdev.anything.preview.analysis.AnalysisContext) -> Unit,
    ) {
        registry.register(LambdaAnalyzer(id, version, supports, body))
    }
}

@PreviewDsl
public class PreviewProjectBuilder internal constructor() {
    private val vfs: InMemoryVfs = InMemoryVfs()
    private val registry: AnalyzerRegistry = AnalyzerRegistry()
    private var graph: TaskGraph? = null

    /** The VFS being seeded; usable inside `tasks { }` via `vfsFile(vfs, …)`. */
    public val projectVfs: VirtualFileSystem get() = vfs

    public fun files(block: PreviewFilesBuilder.() -> Unit) {
        PreviewFilesBuilder(vfs).block()
    }

    public fun analyzers(block: PreviewAnalyzersBuilder.() -> Unit) {
        PreviewAnalyzersBuilder(registry).block()
    }

    public fun tasks(block: TaskGraphBuilder.() -> Unit) {
        check(graph == null) { "tasks { } may only be declared once" }
        // Public entry point: TaskGraphBuilder's constructor/build() are
        // internal to :modules:tasks, so compose through taskGraph { }.
        graph = taskGraph(block)
    }

    internal fun build(): PreviewProject = PreviewProject(vfs, registry, graph ?: TaskGraph(emptyList()))
}

/** A seeded preview session: VFS + analyzers + task graph, ready to run. */
public class PreviewProject internal constructor(
    public val vfs: VirtualFileSystem,
    public val analyzers: AnalyzerRegistry,
    public val taskGraph: TaskGraph,
) {
    /** Every file currently in the VFS, as analysis inputs. */
    public fun analysisFiles(root: VPath = VPath.ROOT): List<AnalysisFile> = vfs.walk(root).mapNotNull { stat ->
        vfs.read(stat.path)?.let { bytes -> AnalysisFile(stat.path.value, bytes) }
    }

    /** Runs all registered analyzers over the current VFS contents. */
    public fun analyze(
        root: VPath = VPath.ROOT,
        sink: CollectingDiagnosticSink = CollectingDiagnosticSink(),
    ): AnalysisRunResult = analyzers.run(analysisFiles(root), sink)
}

public fun previewProject(block: PreviewProjectBuilder.() -> Unit): PreviewProject {
    val builder = PreviewProjectBuilder()
    builder.block()
    return builder.build()
}
