package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Diagnostic
import dev.rotalexdev.anything.preview.analysis.Severity

public data class DeclaredDependency(
    public val configuration: String,
    public val group: String,
    public val artifact: String,
    public val version: String?,
    public val path: String,
    public val offset: Int,
) {
    public val coordinate: String get() = "$group:$artifact"
    public val isDynamicVersion: Boolean
        get() = version != null &&
            (
                version.endsWith("+") ||
                    version == "latest.release" ||
                    version.startsWith("[") ||
                    version.startsWith("(")
                )
    public val isSnapshot: Boolean
        get() = version?.endsWith("-SNAPSHOT") == true
}

/**
 * Gradle dependency analysis: parses declared dependencies from build
 * scripts and version catalogs, then reports duplicates with different
 * versions, dynamic/snapshot versions, test dependencies leaking into
 * implementation, and known-coordinate advice from
 * [GradleDependencyCatalog].
 */
public object DependencyAdvice {

    private val stringDependency = Regex(
        """(implementation|api|compileOnly|runtimeOnly|testImplementation|""" +
            """androidTestImplementation|ksp|kapt|annotationProcessor|""" +
            """debugImplementation|releaseImplementation|classpath)\s*\(?\s*""" +
            """["']([A-Za-z0-9_.-]+):([A-Za-z0-9_.-]+)(?::([^"']+))?["']""",
    )

    private val catalogDependency = Regex(
        """(?m)^([A-Za-z0-9_-]+)\s*=\s*\{\s*group\s*=\s*"([^"]+)"\s*,\s*""" +
            """name\s*=\s*"([^"]+)"(?:\s*,\s*version\.ref\s*=\s*"([^"]+)")?""",
    )

    private val catalogVersion = Regex(
        """(?m)^([A-Za-z0-9_-]+)\s*=\s*"([^"]+)"""",
    )

    public fun parse(files: List<AnalysisFile>): List<DeclaredDependency> {
        val out = ArrayList<DeclaredDependency>()
        val versions = HashMap<String, String>()
        for (file in files) {
            if (file.path.endsWith(".toml")) {
                for (match in catalogVersion.findAll(file.text)) {
                    versions[match.groupValues[1]] = match.groupValues[2]
                }
            }
        }
        for (file in files) {
            val name = file.path.substringAfterLast('/')
            when {
                name.startsWith("build.gradle") ||
                    name.endsWith(".gradle.kts") -> {
                    for (match in stringDependency.findAll(file.text)) {
                        out += DeclaredDependency(
                            configuration = match.groupValues[1],
                            group = match.groupValues[2],
                            artifact = match.groupValues[3],
                            version = match.groupValues[4]
                                .ifEmpty { null },
                            path = file.path,
                            offset = match.range.first,
                        )
                    }
                }
                file.path.endsWith(".toml") -> {
                    for (match in catalogDependency.findAll(file.text)) {
                        val versionRef = match.groupValues[4]
                        out += DeclaredDependency(
                            configuration = "catalog",
                            group = match.groupValues[2],
                            artifact = match.groupValues[3],
                            version = versions[versionRef],
                            path = file.path,
                            offset = match.range.first,
                        )
                    }
                }
            }
        }
        return out
    }

    public fun analyze(files: List<AnalysisFile>): List<Diagnostic> {
        val dependencies = parse(files)
        val diagnostics = ArrayList<Diagnostic>()
        fun report(dependency: DeclaredDependency, code: String, severity: Severity, message: String) {
            val file = files.first { it.path == dependency.path }
            diagnostics += Diagnostic(
                code = code,
                severity = severity,
                message = message,
                span = file.span(
                    dependency.offset,
                    dependency.offset + dependency.coordinate.length,
                ),
                source = "dependency-advice",
            )
        }
        for (dependency in dependencies) {
            checkDependency(dependency, ::report)
        }
        val byCoordinate = dependencies
            .filter { it.version != null }
            .groupBy { it.coordinate }
        for ((coordinate, declarations) in byCoordinate) {
            val distinctVersions = declarations
                .mapNotNull { it.version }.distinct()
            if (distinctVersions.size > 1) {
                report(
                    declarations.first(),
                    "DEP_VERSION_CONFLICT",
                    Severity.WARNING,
                    "$coordinate declared with versions " +
                        distinctVersions.joinToString(),
                )
            }
            if (declarations.size > 1 &&
                declarations.map { it.path }.distinct().size == 1 &&
                declarations.map { it.configuration }.distinct().size == 1
            ) {
                report(
                    declarations.last(),
                    "DEP_DUPLICATE",
                    Severity.INFO,
                    "$coordinate declared ${declarations.size} times",
                )
            }
        }
        return diagnostics.sortedWith(Diagnostic.ORDER)
    }

    private fun checkDependency(
        dependency: DeclaredDependency,
        report: (
            DeclaredDependency,
            String,
            Severity,
            String,
        ) -> Unit,
    ) {
        fun add(code: String, severity: Severity, message: String) {
            report(dependency, code, severity, message)
        }
        if (dependency.isDynamicVersion) {
            add(
                "DEP_DYNAMIC_VERSION",
                Severity.WARNING,
                "Dynamic version ${dependency.version} for " +
                    "${dependency.coordinate} breaks reproducibility",
            )
        }
        if (dependency.isSnapshot) {
            add(
                "DEP_SNAPSHOT_VERSION",
                Severity.WARNING,
                "Snapshot version ${dependency.version} for " +
                    dependency.coordinate,
            )
        }
        if (dependency.version == null &&
            dependency.configuration != "catalog"
        ) {
            add(
                "DEP_NO_VERSION",
                Severity.INFO,
                "No version for ${dependency.coordinate}; " +
                    "expected from a BOM or catalog",
            )
        }
        val known = GradleDependencyCatalog.find(dependency.coordinate)
        if (known != null &&
            dependency.configuration == "implementation" &&
            known.family == "Test"
        ) {
            add(
                "DEP_TEST_IN_IMPLEMENTATION",
                Severity.WARNING,
                "Test library ${dependency.coordinate} declared " +
                    "as implementation",
            )
        }
        if (dependency.artifact.endsWith("-compiler") &&
            dependency.configuration == "implementation"
        ) {
            add(
                "DEP_COMPILER_IN_IMPLEMENTATION",
                Severity.WARNING,
                "Compiler artifact ${dependency.coordinate} " +
                    "should be ksp/kapt, not implementation",
            )
        }
    }

    /** Coordinates in use that the catalog does not know. */
    public fun unknownCoordinates(files: List<AnalysisFile>): List<String> = parse(files)
        .map { it.coordinate }
        .distinct()
        .filter { GradleDependencyCatalog.find(it) == null }
        .sorted()

    /** Families represented, for a dependency overview. */
    public fun familySummary(files: List<AnalysisFile>): Map<String, Int> = parse(files)
        .mapNotNull { GradleDependencyCatalog.find(it.coordinate) }
        .groupingBy { it.family }
        .eachCount()
}
