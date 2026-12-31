package dev.rotalexdev.anything.preview.unified

import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.Test

/**
 * Package-boundary test for the unified architecture (contract:
 * `docs/unificacion-contrato.md`, rationale: `docs/unificacion.md`).
 *
 * The packages are Gradle modules now (`:modules:preview-*`), so the
 * compiler enforces most of this; the test stays as the explicit
 * contract: it reads the unified sources and checks the dependency
 * direction, including references the module graph would only catch
 * indirectly.
 *
 * - `ir` imports nothing from `dev.rotalexdev.anything.preview` (outside `ir` itself)
 * - `spi` -> `ir`; `dsl` -> `ir, spi`; `runtime` -> `ir`; `render` -> `ir`
 * - `frontends` -> `ir, spi, render, xml, compose` (legacy interpreters +
 *   the bounds layout pass; render itself only depends on `ir`, no cycle)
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

    /** Allowed `dev.rotalexdev.anything.preview.*` targets per unified package (own package always allowed). */
    private val allowed: Map<String, Set<String>> = mapOf(
        "ir" to emptySet(),
        "spi" to setOf("ir"),
        "dsl" to setOf("ir", "spi"),
        "runtime" to setOf("ir"),
        "render" to setOf("ir"),
        "frontends" to setOf("ir", "spi", "render", "xml", "compose"),
        "coverage" to setOf("ir", "spi"),
    )

    @Test
    fun `unified sources respect the dependency direction`() {
        val modulesRoot = locateModulesRoot()
        val violations = mutableListOf<String>()
        var checkedFiles = 0
        val presentPackages = mutableSetOf<String>()
        for ((pkg, _) in allowed) {
            val dir = File(
                modulesRoot,
                "preview-$pkg/src/main/kotlin/dev/rotalexdev/anything/preview/unified/$pkg",
            )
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
            "modules/preview-coverage not found under $modulesRoot; boundary scan would check nothing",
        )
        assertTrue(checkedFiles > 0, "boundary scan checked no files under $modulesRoot")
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
            package dev.rotalexdev.anything.preview.unified.ir
            import dev.rotalexdev.anything.preview.unified.spi.FrontendId
            class Node(val id: FrontendId)
        """.trimIndent()
        assertEquals(1, checkSource("ir", "Node.kt", irImportingSpi).size)

        val runtimeUsingFqCompose = """
            package dev.rotalexdev.anything.preview.unified.runtime
            class Eval { val node: dev.rotalexdev.anything.preview.compose.UiNode? = null }
        """.trimIndent()
        assertEquals(1, checkSource("runtime", "Eval.kt", runtimeUsingFqCompose).size)

        val dslImportingFrontends = """
            package dev.rotalexdev.anything.preview.unified.dsl
            import dev.rotalexdev.anything.preview.unified.frontends.XmlFrontend
        """.trimIndent()
        assertEquals(1, checkSource("dsl", "Preview.kt", dslImportingFrontends).size)
    }

    @Test
    fun `checker allows the contract direction and ignores comments and strings`() {
        val coverageUsingSpi = """
            package dev.rotalexdev.anything.preview.unified.coverage
            import dev.rotalexdev.anything.preview.unified.spi.FrontendId
            // dev.rotalexdev.anything.preview.xml is mentioned in a comment: not a dependency.
            class Descriptor(val id: FrontendId) {
                val note: String = "dev.rotalexdev.anything.preview.compose in a string is not a dependency"
                val raw: String = \"\"\"dev.rotalexdev.anything.preview.engine neither\"\"\"
            }
        """.trimIndent()
        assertEquals(emptyList<String>(), checkSource("coverage", "Descriptor.kt", coverageUsingSpi))

        val frontendsUsingLegacy = """
            package dev.rotalexdev.anything.preview.unified.frontends
            import dev.rotalexdev.anything.preview.xml.preview
            import dev.rotalexdev.anything.preview.compose.composeSource
            import dev.rotalexdev.anything.preview.unified.ir.UiNode
            import dev.rotalexdev.anything.preview.unified.spi.PreviewFrontend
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
                "$pkg/$fileName depends on dev.rotalexdev.anything.preview.$target, " +
                    "allowed: ${allowedTargets.sorted().joinToString(", ") { "dev.rotalexdev.anything.preview.$it" }}"
            }
    }

    /**
     * The `dev.rotalexdev.anything.preview.*` packages a source depends on, normalized to
     * the segment the rules speak about: `unified.<pkg>` collapses to
     * `<pkg>`, legacy packages keep their first segment (`xml`, ...).
     */
    private fun previewTargetsIn(source: String): List<String> {
        val code = stripCommentsAndStrings(source)
        val targets = mutableListOf<String>()
        val reference = Regex("""dev\.rotalexdev\.anything\.preview\.([A-Za-z_]\w*)(?:\.([A-Za-z_]\w*))?""")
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
     * Find the `modules/` directory holding the `:modules:preview-*`
     * sources, starting from the working directory and walking up
     * (Gradle runs this module's `test` from the
     * `modules/preview-frontends/` project dir, so the walk reaches the
     * repo root's `modules/`; a manual kotlinc run may start at the repo
     * root). The marker is the
     * coverage module, which must exist for the scan to mean anything.
     * `preview.sources.root` system property overrides the search and
     * must point at that same `modules/` directory.
     */
    private fun locateModulesRoot(): File {
        val marker = "preview-coverage/src/main/kotlin/dev/rotalexdev/anything/preview/unified/coverage"
        System.getProperty("preview.sources.root")?.let { override ->
            val dir = File(override)
            assertTrue(
                File(dir, marker).isDirectory,
                "preview.sources.root=$override has no $marker",
            )
            return dir
        }
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null) {
            val candidate = File(dir, "modules")
            if (File(candidate, marker).isDirectory) return candidate
            dir = dir.parentFile
        }
        fail<Unit>("could not locate modules/$marker from ${System.getProperty("user.dir")}")
        error("unreachable")
    }
}
