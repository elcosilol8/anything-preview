package dev.rotalexdev.anything.preview.analysis

/** One file handed to analyzers. [text] is decoded once, lazily. */
public class AnalysisFile(public val path: String, public val bytes: ByteArray) {
    public val text: String by lazy { bytes.decodeToString() }

    public val extension: String
        get() = path.substringAfterLast('.', missingDelimiterValue = "").lowercase()

    public fun span(startOffset: Int, endOffset: Int): SourceSpan = SourceSpan.of(path, text, startOffset, endOffset)

    /** Span of a 1-based [line], optionally a column range inside it. */
    public fun lineSpan(line: Int, startColumn: Int = 1, endColumn: Int? = null): SourceSpan {
        val lines = text.split('\n')
        val index = (line - 1).coerceIn(0, maxOf(0, lines.size - 1))
        val lineStart = lines.take(index).sumOf { it.length + 1 }
        val lineText = lines.getOrElse(index) { "" }
        val start = lineStart + (startColumn - 1).coerceIn(0, lineText.length)
        val end =
            if (endColumn == null) {
                lineStart + lineText.length
            } else {
                lineStart + (endColumn - 1).coerceIn(0, lineText.length)
            }
        return span(start, maxOf(start, end))
    }

    override fun toString(): String = "AnalysisFile($path, ${bytes.size} bytes)"
}

/** Services an analyzer may use while running. */
public class AnalysisContext internal constructor(
    public val sink: DiagnosticSink,
    private val filesByPath: Map<String, AnalysisFile>,
    private val cancelled: () -> Boolean,
) {
    public fun file(path: String): AnalysisFile? = filesByPath[path]

    public val isCancelled: Boolean get() = cancelled()

    public fun checkCancelled() {
        if (isCancelled) throw AnalysisCancelledException()
    }
}

public class AnalysisCancelledException : RuntimeException("Analysis cancelled")

/**
 * One static check. Implementations must be deterministic for a given file
 * content + [version]: the runner caches results by content hash, so a
 * non-deterministic analyzer would serve stale diagnostics. Bump [version]
 * when the logic changes.
 */
public interface Analyzer {
    public val id: String
    public val version: Int get() = 1

    /** Cheap pre-filter, e.g. by extension. Called before any caching. */
    public fun supports(file: AnalysisFile): Boolean = true

    public fun analyze(file: AnalysisFile, context: AnalysisContext)
}

/** Analyzer defined by a lambda; handy for project-local checks and tests. */
public class LambdaAnalyzer(
    override val id: String,
    override val version: Int = 1,
    private val supportsFile: (AnalysisFile) -> Boolean = { true },
    private val body: (AnalysisFile, AnalysisContext) -> Unit,
) : Analyzer {
    override fun supports(file: AnalysisFile): Boolean = supportsFile(file)
    override fun analyze(file: AnalysisFile, context: AnalysisContext) {
        body(file, context)
    }
}

public class AnalysisRunResult(
    public val diagnostics: List<Diagnostic>,
    public val filesAnalyzed: Int,
    public val filesFromCache: Int,
    public val analyzerFailures: Int,
) {
    public val hasErrors: Boolean get() = diagnostics.any { it.severity == Severity.ERROR }

    override fun toString(): String = "AnalysisRunResult(${diagnostics.size} diagnostics, files=$filesAnalyzed, " +
        "cached=$filesFromCache, failures=$analyzerFailures)"
}

/**
 * Registry + incremental runner.
 *
 * Results are cached per (analyzer id, analyzer version, path, content
 * hash): re-running analysis after editing one file only re-executes the
 * analyzers for that file. An analyzer that throws produces one
 * `ANALYZER_INTERNAL_ERROR` diagnostic for that file and the run continues;
 * cancellation stops the run between files.
 */
public class AnalyzerRegistry {
    private val analyzers = LinkedHashMap<String, Analyzer>()
    private val cache = HashMap<String, List<Diagnostic>>()
    private val lock = Any()

    public fun register(analyzer: Analyzer): AnalyzerRegistry {
        synchronized(lock) {
            require(analyzer.id.isNotBlank()) { "Analyzer id must not be blank" }
            require(analyzer.id !in analyzers) { "Duplicate analyzer id: ${analyzer.id}" }
            analyzers[analyzer.id] = analyzer
        }
        return this
    }

    public fun unregister(id: String): Boolean = synchronized(lock) { analyzers.remove(id) != null }

    public fun registered(): List<Analyzer> = synchronized(lock) { analyzers.values.toList() }

    public fun clearCache() {
        synchronized(lock) { cache.clear() }
    }

    public val cacheSize: Int get() = synchronized(lock) { cache.size }

    public fun run(
        files: List<AnalysisFile>,
        sink: DiagnosticSink = CollectingDiagnosticSink(),
        isCancelled: () -> Boolean = { false },
    ): AnalysisRunResult {
        val registered = registered()
        val filesByPath = files.associateBy { it.path }
        var analyzed = 0
        var fromCache = 0
        var failures = 0
        val collecting = CollectingDiagnosticSink()

        for (file in files) {
            if (isCancelled()) break
            var fileServedFromCache = registered.isNotEmpty()
            for (analyzer in registered) {
                if (!analyzer.supports(file)) continue
                val key = cacheKey(analyzer, file)
                val cached = synchronized(lock) { cache[key] }
                if (cached != null) {
                    collecting.reportAll(cached)
                    continue
                }
                fileServedFromCache = false
                val perAnalyzer = CollectingDiagnosticSink()
                val context =
                    AnalysisContext(
                        sink = DiagnosticSink { diagnostic ->
                            perAnalyzer.report(
                                if (diagnostic.source.isEmpty()) {
                                    diagnostic.copy(source = analyzer.id)
                                } else {
                                    diagnostic
                                },
                            )
                        },
                        filesByPath = filesByPath,
                        cancelled = isCancelled,
                    )
                try {
                    analyzer.analyze(file, context)
                    val produced = perAnalyzer.diagnostics()
                    synchronized(lock) { cache[key] = produced }
                    collecting.reportAll(produced)
                } catch (cancelled: AnalysisCancelledException) {
                    return finish(collecting, sink, analyzed, fromCache, failures)
                } catch (failure: Throwable) {
                    failures++
                    collecting.report(
                        Diagnostic(
                            code = INTERNAL_ERROR_CODE,
                            severity = Severity.ERROR,
                            message =
                            "Analyzer ${analyzer.id} failed on ${file.path}: " +
                                (failure.message ?: failure::class.simpleName),
                            span = SourceSpan.file(file.path),
                            source = analyzer.id,
                        ),
                    )
                }
            }
            analyzed++
            if (fileServedFromCache) fromCache++
        }
        return finish(collecting, sink, analyzed, fromCache, failures)
    }

    private fun finish(
        collecting: CollectingDiagnosticSink,
        sink: DiagnosticSink,
        analyzed: Int,
        fromCache: Int,
        failures: Int,
    ): AnalysisRunResult {
        val diagnostics = collecting.diagnostics()
        sink.reportAll(diagnostics)
        return AnalysisRunResult(diagnostics, analyzed, fromCache, failures)
    }

    private fun cacheKey(analyzer: Analyzer, file: AnalysisFile): String =
        "${analyzer.id}@${analyzer.version}:${file.path}:${contentFingerprint(file.bytes)}"

    public companion object {
        public const val INTERNAL_ERROR_CODE: String = "ANALYZER_INTERNAL_ERROR"
    }
}

/** FNV-1a 64 over the bytes plus length; cache identity, not security. */
internal fun contentFingerprint(bytes: ByteArray): String {
    var hash = -3750763034362895579L
    for (byte in bytes) {
        hash = hash xor (byte.toLong() and 0xFF)
        hash *= 1099511628211L
    }
    return bytes.size.toString() + "-" + hash.toULong().toString(16)
}
