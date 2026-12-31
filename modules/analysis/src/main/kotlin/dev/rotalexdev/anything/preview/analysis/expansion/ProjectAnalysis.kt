package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Diagnostic
import dev.rotalexdev.anything.preview.analysis.Severity
import dev.rotalexdev.anything.preview.analysis.SourceSpan

/**
 * Cross-file project checks that single-file rules cannot do: resource
 * references without definitions, definitions never referenced,
 * duplicate ids across layouts, string format argument mismatches
 * between locales, and import cycles between packages.
 * Lexical, not a full symbol solver (declared limitation).
 */
public object ProjectAnalysis {

    private val resourceRefPattern =
        Regex(
            """@(?:\+id|id|string|color|dimen|drawable|layout|style|attr|array|bool|integer|""" +
                """plurals|menu|navigation|font|raw|xml|anim|animator|""" +
                """transition|interpolator|mipmap)/([A-Za-z0-9_.]+)""",
        )

    private val codeRefPattern =
        Regex(
            """R\.(id|string|color|dimen|drawable|layout|style|attr|array|bool|integer|""" +
                """plurals|menu|navigation|font|raw|xml|anim|animator|""" +
                """transition|interpolator|mipmap)\.([A-Za-z0-9_]+)""",
        )

    public data class ResourceDefinition(public val type: String, public val name: String, public val path: String)

    public data class ResourceReference(
        public val type: String,
        public val name: String,
        public val path: String,
        public val offset: Int,
    )

    private val directoryTypes: List<Pair<String, String>> = listOf(
        "/res/layout" to "layout",
        "/res/drawable" to "drawable",
        "/res/menu" to "menu",
        "/res/navigation" to "navigation",
        "/res/mipmap" to "mipmap",
        "/res/font" to "font",
        "/res/raw" to "raw",
        "/res/xml" to "xml",
        "/res/anim/" to "anim",
        "/res/animator" to "animator",
    )

    private val valuesPattern = Regex(
        """<(string|color|dimen|style|attr|bool|integer|plurals|""" +
            """string-array|integer-array|array)\s+name="([^"]+)"""",
    )

    private val itemPattern =
        Regex("""<item\s+type="(\w+)"\s+name="([^"]+)"""")

    /** Definitions from values XML, layouts, drawables and file names. */
    public fun definitions(files: List<AnalysisFile>): List<ResourceDefinition> {
        val out = ArrayList<ResourceDefinition>()
        for (file in files) {
            out += definitionsOf(file)
        }
        return out
    }

    private fun definitionsOf(file: AnalysisFile): List<ResourceDefinition> {
        val out = ArrayList<ResourceDefinition>()
        val path = file.path
        if ("/res/values" in path && path.endsWith(".xml")) {
            out += valuesDefinitions(file)
        } else {
            val type = directoryTypes
                .firstOrNull { (dir, _) -> dir in path }?.second
            if (type != null) {
                out += ResourceDefinition(type, fileNameNoExt(path), path)
            }
        }
        if (path.endsWith(".xml")) {
            for ((id, _) in XmlScanner.declaredIds(file.text)) {
                out += ResourceDefinition("id", id, path)
            }
        }
        return out
    }

    private fun valuesDefinitions(file: AnalysisFile): List<ResourceDefinition> {
        val out = ArrayList<ResourceDefinition>()
        for (match in valuesPattern.findAll(file.text)) {
            val type = when (match.groupValues[1]) {
                "string-array", "integer-array", "array" -> "array"
                else -> match.groupValues[1]
            }
            out += ResourceDefinition(type, match.groupValues[2], file.path)
        }
        for (match in itemPattern.findAll(file.text)) {
            out += ResourceDefinition(
                match.groupValues[1],
                match.groupValues[2],
                file.path,
            )
        }
        return out
    }

    private fun fileNameNoExt(path: String): String = path.substringAfterLast('/').substringBefore('.')

    public fun references(files: List<AnalysisFile>): List<ResourceReference> {
        val out = ArrayList<ResourceReference>()
        for (file in files) {
            if (file.path.endsWith(".xml")) {
                for (match in resourceRefPattern.findAll(file.text)) {
                    val whole = match.value
                    val type = whole.substringAfter('@')
                        .substringBefore('/').removePrefix("+")
                    out += ResourceReference(
                        type,
                        match.groupValues[1],
                        file.path,
                        match.range.first,
                    )
                }
            }
            if (file.extension == "kt" || file.extension == "java") {
                for (match in codeRefPattern.findAll(file.text)) {
                    out += ResourceReference(
                        match.groupValues[1],
                        match.groupValues[2],
                        file.path,
                        match.range.first,
                    )
                }
            }
        }
        return out
    }

    /** References with no matching definition (excluding android: refs). */
    public fun unresolvedReferences(files: List<AnalysisFile>): List<Diagnostic> {
        val defined = definitions(files)
            .map { it.type + "/" + it.name }.toSet()
        val diagnostics = ArrayList<Diagnostic>()
        val reported = HashSet<String>()
        for (reference in references(files)) {
            val key = reference.type + "/" + reference.name
            if (key in defined) continue
            if (!reported.add(key + "@" + reference.path)) continue
            val file = files.first { it.path == reference.path }
            diagnostics += Diagnostic(
                code = "PROJECT_UNRESOLVED_RESOURCE",
                severity = Severity.ERROR,
                message = "Unresolved resource @$key",
                span = file.span(
                    reference.offset,
                    reference.offset + key.length + 1,
                ),
                source = "project-analysis",
            )
        }
        return diagnostics.sortedWith(Diagnostic.ORDER)
    }

    /** Definitions never referenced anywhere (ids excluded by default). */
    public fun unusedDefinitions(files: List<AnalysisFile>, includeIds: Boolean = false): List<Diagnostic> {
        val referenced = references(files)
            .map { it.type + "/" + it.name }.toSet()
        val diagnostics = ArrayList<Diagnostic>()
        val seen = HashSet<String>()
        for (definition in definitions(files)) {
            val key = definition.type + "/" + definition.name
            val skip = (definition.type == "id" && !includeIds) ||
                !seen.add(key) ||
                key in referenced ||
                definition.name == "app_name"
            if (skip) continue
            diagnostics += Diagnostic(
                code = "PROJECT_UNUSED_RESOURCE",
                severity = Severity.INFO,
                message = "Resource @$key is never referenced",
                span = SourceSpan.file(definition.path),
                source = "project-analysis",
            )
        }
        return diagnostics.sortedWith(Diagnostic.ORDER)
    }

    /** Same id declared in multiple layouts (legal but often a smell). */
    public fun duplicateIds(files: List<AnalysisFile>): List<Diagnostic> {
        val byId = HashMap<String, MutableList<String>>()
        for (file in files) {
            if ("/res/layout" !in file.path) continue
            for ((id, _) in XmlScanner.declaredIds(file.text)) {
                byId.getOrPut(id) { ArrayList() } += file.path
            }
        }
        val diagnostics = ArrayList<Diagnostic>()
        for ((id, paths) in byId) {
            val distinct = paths.distinct()
            if (distinct.size > 1) {
                diagnostics += Diagnostic(
                    code = "PROJECT_DUPLICATE_ID",
                    severity = Severity.INFO,
                    message = "Id @$id declared in ${distinct.size} layouts: " +
                        distinct.joinToString(),
                    span = SourceSpan.file(distinct.first()),
                    source = "project-analysis",
                )
            }
        }
        return diagnostics.sortedWith(Diagnostic.ORDER)
    }

    /**
     * String format specifiers must match across locales: a translation
     * dropping %1$s or adding %2$d crashes or garbles at runtime.
     */
    public fun stringFormatMismatches(files: List<AnalysisFile>): List<Diagnostic> {
        val stringPattern = Regex(
            """<string\s+name="([^"]+)"[^>]*>(.*?)</string>""",
            RegexOption.DOT_MATCHES_ALL,
        )
        val formatPattern = Regex("""%(\d+)\$([a-zA-Z])|%([a-zA-Z])""")
        fun formats(value: String): List<String> = formatPattern.findAll(value).map { match ->
            if (match.groupValues[1].isNotEmpty()) {
                match.groupValues[1] + "$" + match.groupValues[2]
            } else {
                match.groupValues[3]
            }
        }.toList()
        val base = HashMap<String, List<String>>()
        val localized = ArrayList<Triple<String, String, List<String>>>()
        for (file in files) {
            if (!file.path.endsWith("strings.xml")) continue
            val isBase = "/values/strings.xml" in file.path ||
                file.path.endsWith("values/strings.xml")
            for (match in stringPattern.findAll(file.text)) {
                val name = match.groupValues[1]
                val specs = formats(match.groupValues[2])
                if (isBase) {
                    base[name] = specs
                } else {
                    localized += Triple(name, file.path, specs)
                }
            }
        }
        val diagnostics = ArrayList<Diagnostic>()
        for ((name, path, specs) in localized) {
            val expected = base[name] ?: continue
            if (specs != expected) {
                diagnostics += Diagnostic(
                    code = "PROJECT_STRING_FORMAT_MISMATCH",
                    severity = Severity.ERROR,
                    message = "String $name format $specs != base $expected",
                    span = SourceSpan.file(path),
                    source = "project-analysis",
                )
            }
        }
        return diagnostics.sortedWith(Diagnostic.ORDER)
    }

    /** Strings present in base values but missing in a locale. */
    public fun missingTranslations(files: List<AnalysisFile>): List<Diagnostic> {
        val namePattern = Regex("""<string\s+name="([^"]+)"""")
        var baseNames: Set<String> = emptySet()
        val locales = LinkedHashMap<String, Set<String>>()
        for (file in files) {
            if (!file.path.endsWith("strings.xml")) continue
            val names = namePattern.findAll(file.text)
                .map { it.groupValues[1] }.toSet()
            if ("/values/strings.xml" in file.path ||
                file.path.endsWith("values/strings.xml")
            ) {
                baseNames = names
            } else {
                locales[file.path] = names
            }
        }
        val diagnostics = ArrayList<Diagnostic>()
        for ((path, names) in locales) {
            val missing = baseNames - names
            if (missing.isNotEmpty()) {
                diagnostics += Diagnostic(
                    code = "PROJECT_MISSING_TRANSLATIONS",
                    severity = Severity.WARNING,
                    message = "${missing.size} strings missing: " +
                        missing.sorted().take(10).joinToString(),
                    span = SourceSpan.file(path),
                    source = "project-analysis",
                )
            }
        }
        return diagnostics.sortedWith(Diagnostic.ORDER)
    }

    /** Package import cycles (A imports B, B imports A, longer cycles). */
    public fun packageCycles(files: List<AnalysisFile>): List<List<String>> {
        val edges = HashMap<String, MutableSet<String>>()
        for (file in files) {
            if (file.extension != "kt") continue
            val pkg = KotlinScanner.packageName(file.text) ?: continue
            for (import in KotlinScanner.imports(file.text)) {
                val target = import.substringBeforeLast('.', "")
                if (target.isEmpty() || target == pkg) continue
                edges.getOrPut(pkg) { HashSet() } += target
            }
        }
        val cycles = ArrayList<List<String>>()
        val visited = HashSet<String>()
        val stack = ArrayList<String>()
        val onStack = HashSet<String>()
        fun dfs(node: String) {
            visited += node
            stack += node
            onStack += node
            for (next in edges[node].orEmpty()) {
                if (next in onStack) {
                    val start = stack.indexOf(next)
                    cycles += stack.subList(start, stack.size) + next
                } else if (next !in visited && next in edges) {
                    dfs(next)
                }
            }
            stack.removeAt(stack.size - 1)
            onStack -= node
        }
        for (node in edges.keys.sorted()) {
            if (node !in visited) dfs(node)
        }
        return cycles
    }

    public fun analyzeProject(files: List<AnalysisFile>): List<Diagnostic> = (
        unresolvedReferences(files) + unusedDefinitions(files) +
            duplicateIds(files) + stringFormatMismatches(files) +
            missingTranslations(files)
        )
        .sortedWith(Diagnostic.ORDER)
}
