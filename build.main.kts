#!/usr/bin/env kotlin
/*
 * preview-apis build — no Gradle.
 *
 * Usage:
 *   kotlin build.main.kts [task ...] [--lane-d] [--format]
 *                         [--skip-ktlint] [--skip-detekt]
 *
 * Tasks (default: all):
 *   compile       kotlinc src/main -> build/preview-apis.jar (incremental:
 *                 skipped when the source hash is unchanged)
 *   test          compile src/test and run every `fun main` test runner
 *   ktlint        ktlint over sources and this script (--format to autofix)
 *   detekt        detekt-cli jar with detekt.yml (build upon default config)
 *   zip           build/preview-apis.zip (sources, jar, report; deterministic)
 *   resolve-deps  OPTIONAL external-dependency example: runs
 *                 deps/serialization-json.main.kts, which resolves
 *                 kotlinx-serialization-json via @file:DependsOn from Maven
 *                 Central into ~/.m2. Not part of `all`: the library code
 *                 has zero mandatory dependencies and builds offline.
 *   clean         delete build/
 *   all           compile + test + ktlint + detekt + zip
 *
 * --lane-d restricts compile/test/ktlint/detekt to lane D packages
 * (tasks, vfs, analysis, dsl + laned tests), for verifying that lane while
 * other lanes are still in flight. Default scope is the whole tree.
 *
 * Tool discovery (env override first, then the workspace tool dirs, then PATH):
 *   KOTLINC, JAVA_HOME, KTLINT, DETEKT_JAR
 *   ~/workspace/tools/kotlin/kotlinc/bin/kotlinc
 *   ~/workspace/tools/jre-21/current/bin/java
 *   ~/workspace/tools/ktlint-detekt/{ktlint,detekt-cli.jar}
 *
 * A JSON report of every step lands in build/report.json.
 */

import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.system.exitProcess

val root: File = __FILE__.absoluteFile.parentFile
val buildDir = File(root, "build")
val mainJar = File(buildDir, "preview-apis.jar")
val testJar = File(buildDir, "preview-apis-tests.jar")
val zipFile = File(buildDir, "preview-apis.zip")
val reportFile = File(buildDir, "report.json")

val laneDPackages = listOf("tasks", "vfs", "analysis", "dsl")
val argsList = args.toList()
val laneDOnly = "--lane-d" in argsList
val formatMode = "--format" in argsList
val skipKtlint = "--skip-ktlint" in argsList
val skipDetekt = "--skip-detekt" in argsList
val requested = argsList.filter { !it.startsWith("--") }
val knownTasks = listOf("compile", "test", "ktlint", "detekt", "zip", "resolve-deps", "clean", "all")
val unknown = requested - knownTasks.toSet()
if (unknown.isNotEmpty()) {
    System.err.println("Unknown task(s): $unknown. Known: $knownTasks")
    exitProcess(2)
}
val tasks: List<String> =
    when {
        requested.isEmpty() || "all" in requested ->
            listOf("compile", "test", "ktlint", "detekt", "zip")
        else -> requested
    }

// ---------------------------------------------------------------- tools

fun homeDir(): File = File(System.getenv("HOME") ?: System.getProperty("user.home"))

/** Workspace tool dirs: sibling of this project first, then ~/workspace/tools. */
fun workspaceTool(relative: String): List<File> = listOf(
    File(root.parentFile, "tools/$relative"),
    File(homeDir(), "workspace/tools/$relative"),
)

fun firstExecutable(candidates: List<File>): File? = candidates.firstOrNull { it.isFile && it.canExecute() }

fun onPath(name: String): File? = System.getenv("PATH")?.split(File.pathSeparator)
    ?.map { File(it, name) }
    ?.firstOrNull { it.isFile && it.canExecute() }

val javaBin: File =
    firstExecutable(
        listOfNotNull(System.getenv("JAVA_HOME")?.let { File(it, "bin/java") }) +
            workspaceTool("jre-21/current/bin/java"),
    ) ?: onPath("java") ?: error("java not found: set JAVA_HOME")

val kotlincBin: File =
    firstExecutable(
        listOfNotNull(System.getenv("KOTLINC")?.let { File(it) }) +
            workspaceTool("kotlin/kotlinc/bin/kotlinc"),
    ) ?: onPath("kotlinc") ?: error("kotlinc not found: set KOTLINC")

val kotlinBin: File =
    firstExecutable(listOf(File(kotlincBin.parentFile, "kotlin")))
        ?: onPath("kotlin") ?: error("kotlin runner not found next to kotlinc")

val ktlintBin: File? =
    firstExecutable(
        listOfNotNull(System.getenv("KTLINT")?.let { File(it) }) +
            workspaceTool("ktlint-detekt/ktlint"),
    ) ?: onPath("ktlint")

val detektJar: File? =
    (
        listOfNotNull(System.getenv("DETEKT_JAR")?.let { File(it) }) +
            workspaceTool("ktlint-detekt/detekt-cli.jar")
        )
        .firstOrNull { it.isFile }

// ------------------------------------------------------------- processes

data class StepResult(val name: String, val ok: Boolean, val millis: Long, val detail: String)

val stepResults = ArrayList<StepResult>()

fun runProcess(name: String, command: List<String>, extraEnv: Map<String, String> = emptyMap()): Boolean {
    println("==> $name")
    val shown = command.joinToString(" ") { if (' ' in it) "'$it'" else it }
    println("    " + if (shown.length > 220) shown.take(220) + " … (${command.size} args)" else shown)
    val started = System.nanoTime()
    val builder = ProcessBuilder(command)
        .directory(root)
        .inheritIO()
    val env = builder.environment()
    // kotlinc's launcher script needs `java` on PATH; pin both tool dirs.
    env["JAVA_HOME"] = javaBin.parentFile.parentFile.absolutePath
    env["PATH"] = listOf(
        javaBin.parentFile.absolutePath,
        kotlincBin.parentFile.absolutePath,
        env["PATH"] ?: "",
    ).joinToString(File.pathSeparator)
    // The kotlin script runner exports KOTLIN_RUNNER=1; if kotlinc inherits
    // it, its launcher switches to runner mode and treats the first source
    // file as a main class. Always strip it for child processes.
    env.remove("KOTLIN_RUNNER")
    env.putAll(extraEnv)
    val exit = builder.start().waitFor()
    val millis = (System.nanoTime() - started) / 1_000_000
    val ok = exit == 0
    stepResults.add(StepResult(name, ok, millis, "exit=$exit"))
    println("    ${if (ok) "OK" else "FAILED (exit=$exit)"} in ${millis}ms")
    return ok
}

fun recordSkipped(name: String, detail: String) {
    println("==> $name (skipped: $detail)")
    stepResults.add(StepResult(name, true, 0, "skipped: $detail"))
}

// --------------------------------------------------------------- sources

fun kotlinSources(base: File): List<File> {
    if (!base.isDirectory) return emptyList()
    return base.walkTopDown()
        .filter { it.isFile && it.extension == "kt" }
        .filter { file ->
            if (!laneDOnly) {
                true
            } else {
                val path = file.relativeTo(root).path.replace(File.separatorChar, '/')
                laneDPackages.any { pkg -> "/preview/$pkg/" in path } ||
                    "/preview/laned/" in path
            }
        }
        .sortedBy { it.path }
        .toList()
}

fun sourcesHash(files: List<File>): String {
    val digest = MessageDigest.getInstance("SHA-256")
    for (file in files) {
        digest.update(file.relativeTo(root).path.encodeToByteArray())
        digest.update(file.readBytes())
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/** Compiles [sources] to [jar]; returns false on compiler failure. */
fun compileKotlin(name: String, sources: List<File>, jar: File, classpath: List<File>): Boolean {
    if (sources.isEmpty()) {
        recordSkipped(name, "no sources")
        return true
    }
    buildDir.mkdirs()
    val hashFile = File(buildDir, ".${jar.name}.hash")
    val hash = sourcesHash(sources + classpath.filter { it.isFile })
    if (jar.isFile && hashFile.isFile && hashFile.readText().trim() == hash) {
        recordSkipped(name, "up to date (${sources.size} files, hash ${hash.take(12)})")
        return true
    }
    val command = ArrayList<String>()
    command.add(kotlincBin.absolutePath)
    sources.forEach { command.add(it.absolutePath) }
    if (classpath.isNotEmpty()) {
        command.add("-cp")
        command.add(classpath.joinToString(File.pathSeparator) { it.absolutePath })
        // Tests are a friend module of main: internal declarations stay
        // visible to them without widening the public API.
        command.add(
            "-Xfriend-paths=" +
                classpath.joinToString(File.pathSeparator) { it.absolutePath },
        )
    }
    command.addAll(listOf("-jvm-target", "21", "-d", jar.absolutePath, "-include-runtime"))
    val ok = runProcess(name, command)
    if (ok) hashFile.writeText(hash)
    return ok
}

// ----------------------------------------------------------------- tasks

fun taskCompile(): Boolean = compileKotlin(
    "compile",
    kotlinSources(File(root, "src/main/kotlin")),
    mainJar,
    emptyList(),
)

/** Test entry points: package + `<FileName>Kt` for each file with `fun main`. */
fun discoverTestMains(testSources: List<File>): List<String> {
    val packageRegex = Regex("""(?m)^\s*package\s+([\w.]+)""")
    val mainRegex = Regex("""(?m)^\s*(?:public\s+)?fun\s+main\s*\(""")
    return testSources.mapNotNull { file ->
        val text = file.readText()
        if (!mainRegex.containsMatchIn(text)) {
            null
        } else {
            val pkg = packageRegex.find(text)?.groupValues?.get(1)
            val className = file.nameWithoutExtension + "Kt"
            if (pkg == null) className else "$pkg.$className"
        }
    }.sorted()
}

fun taskTest(): Boolean {
    if (!mainJar.isFile && !taskCompile()) return false
    val testSources = kotlinSources(File(root, "src/test/kotlin"))
    if (testSources.isEmpty()) {
        recordSkipped("test", "no test sources")
        return true
    }
    if (!compileKotlin("compile-tests", testSources, testJar, listOf(mainJar))) return false
    val mains = discoverTestMains(testSources)
    if (mains.isEmpty()) {
        recordSkipped("test", "no fun main test runners found")
        return true
    }
    var allOk = true
    for (mainClass in mains) {
        val ok = runProcess(
            "test:$mainClass",
            listOf(
                javaBin.absolutePath,
                "-cp",
                testJar.absolutePath + File.pathSeparator + mainJar.absolutePath,
                mainClass,
            ),
        )
        allOk = allOk && ok
    }
    return allOk
}

fun ktlintTargets(): List<String> {
    val targets = ArrayList<String>()
    if (laneDOnly) {
        for (pkg in laneDPackages) {
            targets.add("src/main/kotlin/dev/rota/preview/$pkg/**/*.kt")
        }
        targets.add("src/test/kotlin/dev/rota/preview/laned/**/*.kt")
    } else {
        targets.add("src/**/*.kt")
    }
    targets.add("build.main.kts")
    targets.add("deps/*.main.kts")
    return targets
}

fun taskKtlint(): Boolean {
    if (skipKtlint) {
        recordSkipped("ktlint", "--skip-ktlint")
        return true
    }
    val ktlint = ktlintBin
    if (ktlint == null) {
        System.err.println("ktlint not found: set KTLINT")
        stepResults.add(StepResult("ktlint", false, 0, "not found"))
        return false
    }
    val command = ArrayList<String>()
    command.add(ktlint.absolutePath)
    if (formatMode) command.add("--format")
    command.addAll(ktlintTargets())
    return runProcess("ktlint", command)
}

fun taskDetekt(): Boolean {
    if (skipDetekt) {
        recordSkipped("detekt", "--skip-detekt")
        return true
    }
    val jar = detektJar
    if (jar == null) {
        System.err.println("detekt-cli.jar not found: set DETEKT_JAR")
        stepResults.add(StepResult("detekt", false, 0, "not found"))
        return false
    }
    val inputs =
        if (laneDOnly) {
            (
                laneDPackages.map { "src/main/kotlin/dev/rota/preview/$it" } +
                    "src/test/kotlin/dev/rota/preview/laned"
                )
                .filter { File(root, it).isDirectory }
        } else {
            listOf("src/main/kotlin", "src/test/kotlin")
        }
    val command = ArrayList<String>()
    command.addAll(
        listOf(
            javaBin.absolutePath,
            "-jar",
            jar.absolutePath,
            "--input",
            inputs.joinToString(","),
            "--excludes",
            "**/build/**",
            "--report",
            "txt:${File(buildDir, "detekt.txt").absolutePath}",
        ),
    )
    val config = File(root, "detekt.yml")
    if (config.isFile) {
        command.addAll(listOf("--config", config.absolutePath, "--build-upon-default-config"))
    }
    buildDir.mkdirs()
    return runProcess("detekt", command)
}

fun taskResolveDeps(): Boolean {
    val script = File(root, "deps/serialization-json.main.kts")
    if (!script.isFile) {
        System.err.println("Missing ${script.path}")
        stepResults.add(StepResult("resolve-deps", false, 0, "missing script"))
        return false
    }
    // Optional: let callers point the Maven local repo elsewhere
    // (PREVIEW_M2_HOME becomes -Duser.home for the script JVM).
    val command = ArrayList<String>()
    command.add(kotlinBin.absolutePath)
    System.getenv("PREVIEW_M2_HOME")?.let { command.add("-J-Duser.home=$it") }
    command.add(script.absolutePath)
    return runProcess("resolve-deps", command)
}

fun taskZip(): Boolean {
    buildDir.mkdirs()
    val started = System.nanoTime()
    val entries = ArrayList<Pair<String, File>>()
    fun addTree(base: File, prefix: String) {
        if (!base.exists()) return
        if (base.isFile) {
            entries.add(prefix to base)
            return
        }
        base.walkTopDown()
            .filter { it.isFile }
            .sortedBy { it.path }
            .forEach { file ->
                val relative = file.relativeTo(base).path.replace(File.separatorChar, '/')
                entries.add("$prefix/$relative" to file)
            }
    }
    addTree(File(root, "src"), "src")
    addTree(File(root, "deps"), "deps")
    for (name in listOf("build.main.kts", ".editorconfig", "detekt.yml")) {
        addTree(File(root, name), name)
    }
    root.listFiles()
        ?.filter { it.isFile && it.name.startsWith("README") }
        ?.sortedBy { it.name }
        ?.forEach { entries.add(it.name to it) }
    if (mainJar.isFile) entries.add("build/preview-apis.jar" to mainJar)
    if (reportFile.isFile) entries.add("build/report.json" to reportFile)

    ZipOutputStream(zipFile.outputStream().buffered()).use { zip ->
        for ((name, file) in entries.sortedBy { it.first }) {
            val entry = ZipEntry(name)
            entry.time = 0 // deterministic archives: same inputs, same zip bytes
            zip.putNextEntry(entry)
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }
    val millis = (System.nanoTime() - started) / 1_000_000
    println("==> zip")
    println("    ${zipFile.path} (${entries.size} entries, ${zipFile.length()} bytes)")
    stepResults.add(StepResult("zip", true, millis, "${entries.size} entries"))
    return true
}

fun taskClean(): Boolean {
    val deleted = buildDir.deleteRecursively()
    println("==> clean (${if (deleted) "build/ deleted" else "nothing to delete"})")
    stepResults.add(StepResult("clean", true, 0, ""))
    return true
}

fun writeReport(ok: Boolean) {
    buildDir.mkdirs()
    fun esc(text: String): String = text.replace("\\", "\\\\").replace("\"", "\\\"")
    val steps = stepResults.joinToString(",\n") { step ->
        "    {\"name\": \"${esc(step.name)}\", \"ok\": ${step.ok}, " +
            "\"millis\": ${step.millis}, \"detail\": \"${esc(step.detail)}\"}"
    }
    reportFile.writeText(
        "{\n" +
            "  \"ok\": $ok,\n" +
            "  \"laneDOnly\": $laneDOnly,\n" +
            "  \"tasks\": [${tasks.joinToString(", ") { "\"$it\"" }}],\n" +
            "  \"steps\": [\n$steps\n  ]\n" +
            "}\n",
    )
    println("Report: ${reportFile.path}")
}

// ------------------------------------------------------------------- run

println("preview-apis build (root=${root.path}, laneDOnly=$laneDOnly, tasks=$tasks)")
var allOk = true
for (task in tasks) {
    val ok =
        when (task) {
            "compile" -> taskCompile()
            "test" -> taskTest()
            "ktlint" -> taskKtlint()
            "detekt" -> taskDetekt()
            "zip" -> taskZip()
            "resolve-deps" -> taskResolveDeps()
            "clean" -> taskClean()
            else -> error("unreachable task: $task")
        }
    allOk = allOk && ok
    if (!ok && task != "ktlint" && task != "detekt") break
}
writeReport(allOk)
println(if (allOk) "BUILD OK" else "BUILD FAILED")
exitProcess(if (allOk) 0 else 1)
