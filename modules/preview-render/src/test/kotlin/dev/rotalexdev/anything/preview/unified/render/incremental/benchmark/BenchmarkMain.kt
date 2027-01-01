package dev.rotalexdev.anything.preview.unified.render.incremental.benchmark

import dev.rotalexdev.anything.preview.unified.render.incremental.IncrementalBenchmarks

/**
 * Manual benchmark entry point: prints the p50/p95/p99 markdown table.
 * It lives in this subpackage because Lane3Tests already declares the
 * top-level `main()` of the incremental package; two in one package do
 * not compile. Not a test: no mainRunners registration.
 */
public fun main() {
    val report = IncrementalBenchmarks().run()
    println(report.toMarkdown())
}
