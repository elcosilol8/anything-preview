package dev.rota.preview.unified

import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.Test

/**
 * Package-boundary test for the unified architecture (contract:
 * `docs/unificacion-contrato.md`, rationale: `docs/unificacion.md`).
 *
 * Until the packages become Gradle modules, this test is the boundary:
 * it reads the unified sources and checks the dependency direction.
 *
 * - `ir` imports nothing from `dev.rota.preview` (outside `ir` itself)
 * - `spi` -> `ir`; `dsl` -> `ir, spi`; `runtime` -> `ir`; `render` -> `ir`
 * - `frontends` -> `ir, spi, xml, compose` (the legacy interpreters)
 * - `coverage` -> `ir, spi`
 * - nobody inside `unified` imports `frontends` (only the app / registry
 *   wiring outside `unified` may), which the rules above already imply
 *
 * Both `import` lines and fully-qualified references in code are checked,
 * after stripping comments and string literals, so neither a comment
 * mentioning a package nor an FQ name smuggled past the imports counts or
 * slips through. Directories of parallel lanes that do not exist yet are
 * tolerated (skipped), but `coverage` must exist and be checked: a scan
 * that checked nothing would be a silent pass, which is worse than no test.
 */
class CoverageBoundaryTest {

    /** Allowed `dev.rota.preview.*` targets per unified package (own package always allowed). */
    private val allowed: Map<String, Set<String>> = mapOf(
        "ir" to emptySet(),
        "spi" to setOf("ir"),
        "dsl" to setOf("ir", "spi"),
        "runtime" to setOf("ir"),
        "render" to setOf("ir"),
        "frontends" to setOf("ir", "spi", "xml", "compose"),
        "coverage" to setOf("ir", "spi"),
    )

    @Test
    fun `unified sources respect the dependency direction`() {
        val unifiedRoot = locateUnifiedRoot()
        val violations = mutableListOf<String>()
        var checkedFiles = 0
        val presentPackages = mutableSetOf<String>()
        for ((pkg, _) in allowed) {
            val dir = File(unifiedRoot, pkg)
            if (!dir.isDirectory) continue // parallel lane not landed yet: tolerated
            presentPackages += pkg
            dir.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .sortedBy { it.path }
                .forEach { file ->
                    checkedFiles++
                    violations += checkSource(pkg, file.name, file.readText())
                }
        }
        assertTrue(
            "coverage" in presentPackages,
            "unified/coverage not found under $unifiedRoot; boundary scan would check nothing",
        )
        assertTrue(checkedFiles > 0, "boundary scan checked no files under $unifiedRoot")
        if (violations.isNotEmpty()) {
            fail<Unit>(
                "package boundary violations (see docs/unificacion.md):\n" +
                    violations.joinToString("\n") { "  - $it" },
            )
        }
        println(
            "boundary scan: $checkedFiles files in packages $presentPackages; " +
                "absent (tolerated): ${allowed.keys - presentPackages}",
        )
    }

    @Test
    fun `checker catches forbidden imports and fully-qualified references`() {
        val irImportingSpi = """
            package dev.rota.preview.unified.ir
            import dev.rota.preview.unified.spi.FrontendId
            class Node(val id: FrontendId)
        """.trimIndent()
        assertEquals(1, checkSource("ir", "Node.kt", irImportingSpi).size)

        val runtimeUsingFqCompose = """
            package dev.rota.preview.unified.runtime
            class Eval { val node: dev.rota.preview.compose.UiNode? = null }
        """.trimIndent()
        assertEquals(1, checkSource("runtime", "Eval.kt", runtimeUsingFqCompose).size)

        val dslImportingFrontends = """
            package dev.rota.preview.unified.dsl
            import dev.rota.preview.unified.frontends.XmlFrontend
        """.trimIndent()
        assertEquals(1, checkSource("dsl", "Preview.kt", dslImportingFrontends).size)
    }

    @Test
    fun `checker allows the contract direction and ignores comments and strings`() {
        val coverageUsingSpi = """
            package dev.rota.preview.unified.coverage
            import dev.rota.preview.unified.spi.FrontendId
            // dev.rota.preview.xml is mentioned in a comment: not a dependency.
            class Descriptor(val id: FrontendId) {
                val note: String = "dev.rota.preview.compose in a string is not a dependency"
                val raw: String = \"\"\"dev.rota.preview.engine neither\"\"\"
            }
        """.trimIndent()
        assertEquals(emptyList<String>(), checkSource("coverage", "Descriptor.kt", coverageUsingSpi))

        val frontendsUsingLegacy = """
            package dev.rota.preview.unified.frontends
            import dev.rota.preview.xml.preview
            import dev.rota.preview.compose.composeSource
            import dev.rota.preview.unified.ir.UiNode
            import dev.rota.preview.unified.spi.PreviewFrontend
        """.trimIndent()
        assertEquals(emptyList<String>(), checkSource("frontends", "XmlFrontend.kt", frontendsUsingLegacy))
    }

    /** Violations of the boundary rules in one source file of package [pkg]. */
    private fun checkSource(pkg: String, fileName: String, source: String): List<String> {
        val allowedTargets = allowed.getValue(pkg) + pkg
        return previewTargetsIn(source)
            .filter { it !in allowedTargets }
            .distinct()
            .map { target ->
                "$pkg/$fileName depends on dev.rota.preview.$target, " +
                    "allowed: ${allowedTargets.sorted().joinToString(", ") { "dev.rota.preview.$it" }}"
            }
    }

    /**
     * The `dev.rota.preview.*` packages a source depends on, normalized to
     * the segment the rules speak about: `unified.<pkg>` collapses to
     * `<pkg>`, legacy packages keep their first segment (`xml`, ...).
     */
    private fun previewTargetsIn(source: String): List<String> {
        val code = stripCommentsAndStrings(source)
        val targets = mutableListOf<String>()
        val reference = Regex("""dev\.rota\.preview\.([A-Za-z_]\w*)(?:\.([A-Za-z_]\w*))?""")
        for (match in reference.findAll(code)) {
            val first = match.groupValues[1]
            val second = match.groupValues[2]
            targets += if (first == "unified" && second.isNotEmpty()) second else first
        }
        return targets
    }

    /** Remove block/line comments, string literals (raw and escaped) and
     * char literals, preserving newlines so positions stay meaningful. */
    private fun stripCommentsAndStrings(source: String): String {
        val out = StringBuilder(source.length)
        var i = 0
        while (i < source.length) {
            i = when {
                source.startsWith("/*", i) -> stripBlockComment(source, i, out)
                source.startsWith("//", i) -> stripLineComment(source, i)
                source.startsWith("\"\"\"", i) -> stripRawString(source, i, out)
                source[i] == '"' -> stripQuotedString(source, i, out)
                source[i] == '\'' -> stripCharLiteral(source, i, out)
                else -> {
                    out.append(source[i])
                    i + 1
                }
            }
        }
        return out.toString()
    }

    /** Skips a (possibly nested) block comment starting at [start]; newlines
     * inside it are kept in [out]. Returns the index just past the comment. */
    private fun stripBlockComment(source: String, start: Int, out: StringBuilder): Int {
        var depth = 1
        var i = start + 2
        while (i < source.length && depth > 0) {
            when {
                source.startsWith("/*", i) -> {
                    depth++
                    i += 2
                }
                source.startsWith("*/", i) -> {
                    depth--
                    i += 2
                }
                else -> {
                    if (source[i] == '\n') out.append('\n')
                    i++
                }
            }
        }
        out.append(' ')
        return i
    }

    /** Skips a line comment starting at [start]; the newline itself is kept
     * by the caller loop. Returns the index of the newline (or the end). */
    private fun stripLineComment(source: String, start: Int): Int {
        var i = start
        while (i < source.length && source[i] != '\n') i++
        return i
    }

    /** Skips a raw string starting at [start], keeping its newlines in [out]
     * and writing an empty string literal in its place. */
    private fun stripRawString(source: String, start: Int, out: StringBuilder): Int {
        var i = start + 3
        while (i < source.length && !source.startsWith("\"\"\"", i)) {
            if (source[i] == '\n') out.append('\n')
            i++
        }
        out.append("\"\"")
        return minOf(i + 3, source.length)
    }

    /** Skips an escaped string literal starting at [start], writing an empty
     * string literal in its place. */
    private fun stripQuotedString(source: String, start: Int, out: StringBuilder): Int {
        var i = start + 1
        while (i < source.length && source[i] != '"' && source[i] != '\n') {
            if (source[i] == '\\') i++
            i++
        }
        out.append("\"\"")
        return minOf(i + 1, source.length)
    }

    /** Skips a char literal starting at [start] when it closes on the same
     * line shortly; otherwise the quote is an apostrophe and is kept. */
    private fun stripCharLiteral(source: String, start: Int, out: StringBuilder): Int {
        val close = source.indexOf('\'', start + 1)
        return if (close in (start + 1)..(start + 4) && !source.substring(start, close).contains('\n')) {
            out.append("' '")
            close + 1
        } else {
            out.append(source[start])
            start + 1
        }
    }

    /**
     * Find `core/src/main/kotlin/dev/rota/preview/unified` starting from the
     * working directory and walking up (Gradle runs `:core:test` from the
     * `core/` project dir; a manual kotlinc run may start at the repo root).
     * `preview.sources.root` system property overrides the search.
     */
    private fun locateUnifiedRoot(): File {
        val suffix = "src/main/kotlin/dev/rota/preview/unified"
        System.getProperty("preview.sources.root")?.let { override ->
            val dir = File(override)
            assertTrue(dir.isDirectory, "preview.sources.root=$override is not a directory")
            return dir
        }
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null) {
            for (candidate in listOf(File(dir, "core/$suffix"), File(dir, suffix))) {
                if (candidate.isDirectory) return candidate
            }
            dir = dir.parentFile
        }
        fail<Unit>("could not locate unified sources ($suffix) from ${System.getProperty("user.dir")}")
        error("unreachable")
    }
}
