package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/**
 * Tree validation, retention policies and aggregate queries.
 *
 * Validation checks are small pure functions over [FileFacts]; the built-in
 * set covers naming, encoding, content and hygiene problems that break
 * previews or pollute repositories. Retention plans are computed before
 * anything is deleted. Queries aggregate a tree by extension, directory,
 * depth, category or size bucket.
 */

public enum class ValidationSeverity(public val label: String) {
    ERROR("error"),
    WARNING("warning"),
    INFO("info"),
}

/** Facts about one file handed to validation checks. */
public class FileFacts(public val path: VPath, public val sizeBytes: Long, public val bytes: ByteArray) {
    public val name: String get() = path.name

    public val extension: String get() = PathAlgebra.normalizedExtension(path)

    public val depth: Int get() = path.segments.size

    public val isHidden: Boolean get() = PathAlgebra.isHidden(path)

    public val category: FileCategory get() = MimeCatalog.categoryOf(path)

    public val isTextLike: Boolean get() = MimeCatalog.isTextLike(path)

    public val text: String by lazy {
        if (bytes.isEmpty()) "" else TextEncoding.decodeLenient(bytes)
    }
}

/** One validation finding. */
public data class ValidationIssue(
    public val code: String,
    public val severity: ValidationSeverity,
    public val path: VPath,
    public val message: String,
) {
    public fun format(): String = "$path: ${severity.label} $code $message"
}

/** A named check: returns a message when [FileFacts] violates it. */
public class ValidationCheck(
    public val code: String,
    public val severity: ValidationSeverity,
    public val description: String,
    private val predicate: (FileFacts) -> String?,
) {
    public fun check(facts: FileFacts): ValidationIssue? =
        predicate(facts)?.let { ValidationIssue(code, severity, facts.path, it) }
}

/** Built-in validation checks; compose subsets or use [all]. */
// One factory per builtin check by design.
@Suppress("TooManyFunctions")
public object BuiltinValidations {
    private val SOURCE_EXTENSIONS: Set<String> =
        setOf("kt", "kts", "java", "c", "h", "cpp", "py", "js", "ts", "go", "rs")

    private val SECRET_PATTERN: Regex = Regex(
        "(?i)(api[_-]?key|secret|password|passwd|token)\\s*[:=]\\s*[\"'][^\"']{8,}[\"']",
    )

    /** File has zero bytes. */
    public fun emptyFileCheck(): ValidationCheck = ValidationCheck(
        code = "EMPTY_FILE",
        severity = ValidationSeverity.WARNING,
        description = "File has zero bytes",
    ) { facts ->
        if (facts.sizeBytes == 0L) "file is empty" else null
    }

    /** File larger than 10 MiB. */
    public fun hugeFileCheck(): ValidationCheck = ValidationCheck(
        code = "HUGE_FILE",
        severity = ValidationSeverity.WARNING,
        description = "File larger than 10 MiB",
    ) { facts ->
        if (facts.sizeBytes > 10L * 1024 * 1024) "file is larger than 10 MiB" else null
    }

    /** File name has no extension. */
    public fun noExtensionCheck(): ValidationCheck = ValidationCheck(
        code = "NO_EXTENSION",
        severity = ValidationSeverity.INFO,
        description = "File name has no extension",
    ) { facts ->
        if (facts.extension.isEmpty() && !facts.name.startsWith(".")) "file has no extension" else null
    }

    /** Extension is not lowercase. */
    public fun uppercaseExtensionCheck(): ValidationCheck = ValidationCheck(
        code = "UPPERCASE_EXTENSION",
        severity = ValidationSeverity.INFO,
        description = "Extension is not lowercase",
    ) { facts ->
        if (facts.extension != facts.extension.lowercase()) "extension should be lowercase" else null
    }

    /** File name contains spaces. */
    public fun spacesInNameCheck(): ValidationCheck = ValidationCheck(
        code = "SPACES_IN_NAME",
        severity = ValidationSeverity.WARNING,
        description = "File name contains spaces",
    ) { facts ->
        if (' ' in facts.name) "file name contains spaces" else null
    }

    /** File name contains non-ASCII characters. */
    public fun nonAsciiNameCheck(): ValidationCheck = ValidationCheck(
        code = "NON_ASCII_NAME",
        severity = ValidationSeverity.INFO,
        description = "File name contains non-ASCII characters",
    ) { facts ->
        if (facts.name.any { it.code > 127 }) "file name is not ASCII" else null
    }

    /** File name longer than 64 chars. */
    public fun longNameCheck(): ValidationCheck = ValidationCheck(
        code = "LONG_NAME",
        severity = ValidationSeverity.WARNING,
        description = "File name longer than 64 chars",
    ) { facts ->
        if (facts.name.length > 64) "file name is very long" else null
    }

    /** Path longer than 200 chars. */
    public fun longPathCheck(): ValidationCheck = ValidationCheck(
        code = "LONG_PATH",
        severity = ValidationSeverity.WARNING,
        description = "Path longer than 200 chars",
    ) { facts ->
        if (facts.path.value.length > 200) "path is very long" else null
    }

    /** Path deeper than 10 segments. */
    public fun deepPathCheck(): ValidationCheck = ValidationCheck(
        code = "DEEP_PATH",
        severity = ValidationSeverity.INFO,
        description = "Path deeper than 10 segments",
    ) { facts ->
        if (facts.depth > 10) "path is deeply nested" else null
    }

    /** Hidden dot-file in tree. */
    public fun hiddenFileCheck(): ValidationCheck = ValidationCheck(
        code = "HIDDEN_FILE",
        severity = ValidationSeverity.INFO,
        description = "Hidden dot-file in tree",
    ) { facts ->
        if (facts.isHidden) "hidden file" else null
    }

    /** Backup/temp file committed. */
    public fun backupFileCheck(): ValidationCheck = ValidationCheck(
        code = "BACKUP_FILE",
        severity = ValidationSeverity.WARNING,
        description = "Backup/temp file committed",
    ) { facts ->
        if (PathAlgebra.isBackupName(facts.path)) "backup or temp file" else null
    }

    /** File inside generated/build directory. */
    public fun generatedDirCheck(): ValidationCheck = ValidationCheck(
        code = "GENERATED_DIR",
        severity = ValidationSeverity.WARNING,
        description = "File inside generated/build directory",
    ) { facts ->
        if (PathAlgebra.isInGeneratedDir(facts.path)) "file inside generated directory" else null
    }

    /** Windows reserved device name. */
    public fun windowsReservedCheck(): ValidationCheck = ValidationCheck(
        code = "WINDOWS_RESERVED",
        severity = ValidationSeverity.ERROR,
        description = "Windows reserved device name",
    ) { facts ->
        if (PathAlgebra.isWindowsReservedName(facts.name)) "name is reserved on Windows" else null
    }

    /** Name ends with a dot. */
    public fun trailingDotCheck(): ValidationCheck = ValidationCheck(
        code = "TRAILING_DOT",
        severity = ValidationSeverity.ERROR,
        description = "Name ends with a dot",
    ) { facts ->
        if (facts.name.endsWith('.')) "name ends with '.'" else null
    }

    /** Compound extension like .tar.gz. */
    public fun doubleExtensionCheck(): ValidationCheck = ValidationCheck(
        code = "DOUBLE_EXTENSION",
        severity = ValidationSeverity.INFO,
        description = "Compound extension like .tar.gz",
    ) { facts ->
        if (PathAlgebra.extensions(facts.path).size > 1) "compound extension" else null
    }

    /** Text-like file is not valid UTF-8. */
    public fun invalidUtf8Check(): ValidationCheck = ValidationCheck(
        code = "INVALID_UTF8",
        severity = ValidationSeverity.ERROR,
        description = "Text-like file is not valid UTF-8",
    ) { facts ->
        if (facts.isTextLike &&
            facts.bytes.isNotEmpty() &&
            !TextEncoding.isValidUtf8(facts.bytes)
        ) {
            "text file is not valid UTF-8"
        } else {
            null
        }
    }

    /** Binary bytes in a text-like file. */
    public fun binaryInTextFileCheck(): ValidationCheck = ValidationCheck(
        code = "BINARY_IN_TEXT",
        severity = ValidationSeverity.ERROR,
        description = "Binary bytes in a text-like file",
    ) { facts ->
        if (facts.isTextLike &&
            facts.bytes.isNotEmpty() &&
            !TextEncoding.looksLikeText(facts.bytes)
        ) {
            "binary content in text file"
        } else {
            null
        }
    }

    /** Text file without final newline. */
    public fun missingFinalNewlineCheck(): ValidationCheck = ValidationCheck(
        code = "NO_FINAL_NEWLINE",
        severity = ValidationSeverity.INFO,
        description = "Text file without final newline",
    ) { facts ->
        if (facts.isTextLike && facts.text.isNotEmpty() && !facts.text.endsWith("\n")) "missing final newline" else null
    }

    /** CRLF line endings in source. */
    public fun crlfInSourceCheck(): ValidationCheck = ValidationCheck(
        code = "CRLF_IN_SOURCE",
        severity = ValidationSeverity.INFO,
        description = "CRLF line endings in source",
    ) { facts ->
        if (facts.extension in SOURCE_EXTENSIONS && "\r\n" in facts.text) "CRLF line endings in source file" else null
    }

    /** Tab indentation in Kotlin source. */
    public fun tabsInKotlinCheck(): ValidationCheck = ValidationCheck(
        code = "TABS_IN_KOTLIN",
        severity = ValidationSeverity.WARNING,
        description = "Tab indentation in Kotlin source",
    ) { facts ->
        if (facts.extension == "kt" &&
            facts.text.lines().any { it.startsWith("\t") }
        ) {
            "tab indentation in Kotlin file"
        } else {
            null
        }
    }

    /** Trailing whitespace on some line. */
    public fun trailingWhitespaceCheck(): ValidationCheck = ValidationCheck(
        code = "TRAILING_WHITESPACE",
        severity = ValidationSeverity.INFO,
        description = "Trailing whitespace on some line",
    ) { facts ->
        if (facts.isTextLike &&
            facts.text.lines().any { it.endsWith(' ') || it.endsWith('\t') }
        ) {
            "trailing whitespace"
        } else {
            null
        }
    }

    /** TODO/FIXME marker present. */
    public fun todoMarkerCheck(): ValidationCheck = ValidationCheck(
        code = "TODO_MARKER",
        severity = ValidationSeverity.INFO,
        description = "TODO/FIXME marker present",
    ) { facts ->
        if ("TODO" in facts.text || "FIXME" in facts.text) "TODO/FIXME marker present" else null
    }

    /** Content looks like a hardcoded secret. */
    public fun secretLikeCheck(): ValidationCheck = ValidationCheck(
        code = "SECRET_LIKE",
        severity = ValidationSeverity.ERROR,
        description = "Content looks like a hardcoded secret",
    ) { facts ->
        if (SECRET_PATTERN.containsMatchIn(facts.text)) "possible hardcoded secret" else null
    }

    /** Cleartext http:// URL in content. */
    public fun cleartextUrlCheck(): ValidationCheck = ValidationCheck(
        code = "CLEARTEXT_URL",
        severity = ValidationSeverity.WARNING,
        description = "Cleartext http:// URL in content",
    ) { facts ->
        if ("http://" in facts.text &&
            "http://schemas.android.com" !in facts.text &&
            "http://www.w3.org" !in facts.text
        ) {
            "cleartext http:// URL"
        } else {
            null
        }
    }

    /** Image larger than 1 MiB. */
    public fun largeImageCheck(): ValidationCheck = ValidationCheck(
        code = "LARGE_IMAGE",
        severity = ValidationSeverity.WARNING,
        description = "Image larger than 1 MiB",
    ) { facts ->
        if (facts.category == FileCategory.IMAGE && facts.sizeBytes > 1024L * 1024) "image larger than 1 MiB" else null
    }

    /** XML file larger than 256 KiB. */
    public fun oversizedXmlCheck(): ValidationCheck = ValidationCheck(
        code = "OVERSIZED_XML",
        severity = ValidationSeverity.INFO,
        description = "XML file larger than 256 KiB",
    ) { facts ->
        if (facts.extension == "xml" && facts.sizeBytes > 256L * 1024) "XML file larger than 256 KiB" else null
    }

    /** Very long lines suggest minified/generated source. */
    public fun minifiedSourceCheck(): ValidationCheck = ValidationCheck(
        code = "MINIFIED_SOURCE",
        severity = ValidationSeverity.INFO,
        description = "Very long lines suggest minified/generated source",
    ) { facts ->
        if (facts.isTextLike && facts.text.lines().any { it.length > 500 }) "line longer than 500 chars" else null
    }

    /** Mixed LF/CRLF line endings. */
    public fun mixedLineEndingsCheck(): ValidationCheck = ValidationCheck(
        code = "MIXED_LINE_ENDINGS",
        severity = ValidationSeverity.WARNING,
        description = "Mixed LF/CRLF line endings",
    ) { facts ->
        if (facts.isTextLike &&
            TextEncoding.lineEndingOf(facts.text) == LineEnding.MIXED
        ) {
            "mixed line endings"
        } else {
            null
        }
    }

    /** UTF-8 BOM in source file. */
    public fun bomInSourceCheck(): ValidationCheck = ValidationCheck(
        code = "BOM_IN_SOURCE",
        severity = ValidationSeverity.WARNING,
        description = "UTF-8 BOM in source file",
    ) { facts ->
        if (facts.extension in SOURCE_EXTENSIONS &&
            TextEncoding.bomCharset(facts.bytes) != null
        ) {
            "byte-order mark in source file"
        } else {
            null
        }
    }

    /** XML file without a root element. */
    public fun emptyXmlCheck(): ValidationCheck = ValidationCheck(
        code = "EMPTY_XML",
        severity = ValidationSeverity.ERROR,
        description = "XML file without a root element",
    ) { facts ->
        if (facts.extension == "xml" &&
            facts.text.isNotBlank() &&
            '<' !in facts.text
        ) {
            "XML file has no elements"
        } else {
            null
        }
    }

    /** JSON root is not an object or array. */
    public fun jsonNotObjectCheck(): ValidationCheck = ValidationCheck(
        code = "JSON_NOT_OBJECT",
        severity = ValidationSeverity.INFO,
        description = "JSON root is not an object or array",
    ) { facts ->
        val trimmed = facts.text.trim()
        val scalarRoot = trimmed.isNotEmpty() &&
            !trimmed.startsWith("{") &&
            !trimmed.startsWith("[")
        if (facts.extension == "json" && scalarRoot) {
            "JSON root is a scalar"
        } else {
            null
        }
    }

    /** Dynamic dependency version (+). */
    public fun gradleDynamicVersionCheck(): ValidationCheck = ValidationCheck(
        code = "DYNAMIC_VERSION",
        severity = ValidationSeverity.WARNING,
        description = "Dynamic dependency version (+)",
    ) { facts ->
        if (facts.name.endsWith(".gradle") ||
            (facts.name.endsWith(".gradle.kts") && ":+" in facts.text)
        ) {
            "dynamic dependency version"
        } else {
            null
        }
    }

    /** Keystore file inside the tree. */
    public fun keystoreInTreeCheck(): ValidationCheck = ValidationCheck(
        code = "KEYSTORE_IN_TREE",
        severity = ValidationSeverity.ERROR,
        description = "Keystore file inside the tree",
    ) { facts ->
        if (facts.extension in setOf("jks", "keystore", "p12")) "keystore should not be in the tree" else null
    }

    /** .env file inside the tree. */
    public fun envFileInTreeCheck(): ValidationCheck = ValidationCheck(
        code = "ENV_FILE",
        severity = ValidationSeverity.ERROR,
        description = ".env file inside the tree",
    ) { facts ->
        if (facts.name == ".env" || facts.name.startsWith(".env.")) "environment file in tree" else null
    }

    /** local.properties inside the tree. */
    public fun localPropertiesCheck(): ValidationCheck = ValidationCheck(
        code = "LOCAL_PROPERTIES",
        severity = ValidationSeverity.WARNING,
        description = "local.properties inside the tree",
    ) { facts ->
        if (facts.name == "local.properties") "local.properties is machine-specific" else null
    }

    /** Built APK/AAB inside the tree. */
    public fun apkInTreeCheck(): ValidationCheck = ValidationCheck(
        code = "APK_IN_TREE",
        severity = ValidationSeverity.WARNING,
        description = "Built APK/AAB inside the tree",
    ) { facts ->
        if (facts.extension in setOf("apk", "aab")) "built artifact in tree" else null
    }

    public fun all(): List<ValidationCheck> = listOf(
        emptyFileCheck(),
        hugeFileCheck(),
        noExtensionCheck(),
        uppercaseExtensionCheck(),
        spacesInNameCheck(),
        nonAsciiNameCheck(),
        longNameCheck(),
        longPathCheck(),
        deepPathCheck(),
        hiddenFileCheck(),
        backupFileCheck(),
        generatedDirCheck(),
        windowsReservedCheck(),
        trailingDotCheck(),
        doubleExtensionCheck(),
        invalidUtf8Check(),
        binaryInTextFileCheck(),
        missingFinalNewlineCheck(),
        crlfInSourceCheck(),
        tabsInKotlinCheck(),
        trailingWhitespaceCheck(),
        todoMarkerCheck(),
        secretLikeCheck(),
        cleartextUrlCheck(),
        largeImageCheck(),
        oversizedXmlCheck(),
        minifiedSourceCheck(),
        mixedLineEndingsCheck(),
        bomInSourceCheck(),
        emptyXmlCheck(),
        jsonNotObjectCheck(),
        gradleDynamicVersionCheck(),
        keystoreInTreeCheck(),
        envFileInTreeCheck(),
        localPropertiesCheck(),
        apkInTreeCheck(),
    )

    public fun errorsOnly(): List<ValidationCheck> = all().filter { it.severity == ValidationSeverity.ERROR }

    public fun byCode(code: String): ValidationCheck? = all().firstOrNull { it.code == code }
}

/** Runs checks over a tree, plus tree-level checks (duplicates, collisions). */
public class TreeValidator(
    private val checks: List<ValidationCheck> = BuiltinValidations.all(),
    public val maxContentBytes: Long = 2L * 1024 * 1024,
) {
    public fun validate(
        vfs: VirtualFileSystem,
        root: VPath = VPath.ROOT,
        ignore: IgnoreRules = IgnoreRules.EMPTY,
    ): List<ValidationIssue> {
        val issues = ArrayList<ValidationIssue>()
        val stats = vfs.walk(root).filter { !ignore.isIgnored(it.path) }
        for (stat in stats) {
            val bytes = if (stat.sizeBytes <= maxContentBytes) {
                vfs.read(stat.path) ?: ByteArray(0)
            } else {
                ByteArray(0)
            }
            val facts = FileFacts(stat.path, stat.sizeBytes, bytes)
            for (check in checks) {
                check.check(facts)?.let { issues.add(it) }
            }
        }
        issues.addAll(duplicateContentIssues(vfs, stats.map { it.path }))
        issues.addAll(caseCollisionIssues(stats.map { it.path }))
        issues.addAll(emptyDirectoryIssues(vfs, root))
        return issues.sortedWith(
            compareBy<ValidationIssue> { it.severity.ordinal }
                .thenBy { it.path.value }
                .thenBy { it.code },
        )
    }

    public fun duplicateContentIssues(vfs: VirtualFileSystem, paths: List<VPath>): List<ValidationIssue> {
        val byHash = HashMap<String, MutableList<VPath>>()
        for (path in paths) {
            val bytes = vfs.read(path) ?: continue
            if (bytes.isEmpty()) continue
            byHash.getOrPut(Hashes.sha256Hex(bytes)) { ArrayList() }.add(path)
        }
        return byHash.values.filter { it.size > 1 }.flatMap { group ->
            group.map { path ->
                ValidationIssue(
                    code = "DUPLICATE_CONTENT",
                    severity = ValidationSeverity.INFO,
                    path = path,
                    message = "identical content also at " +
                        group.filter { it != path }.joinToString(", "),
                )
            }
        }
    }

    public fun caseCollisionIssues(paths: List<VPath>): List<ValidationIssue> =
        PathAlgebra.caseCollisions(paths).flatMap { group ->
            group.map { path ->
                ValidationIssue(
                    code = "CASE_COLLISION",
                    severity = ValidationSeverity.ERROR,
                    path = path,
                    message = "path differs only by case from " +
                        group.filter { it != path }.joinToString(", "),
                )
            }
        }

    public fun emptyDirectoryIssues(vfs: VirtualFileSystem, root: VPath): List<ValidationIssue> {
        val issues = ArrayList<ValidationIssue>()
        fun visit(directory: VPath) {
            val children = vfs.list(directory)
            if (children.isEmpty() && directory != root) {
                issues.add(
                    ValidationIssue(
                        code = "EMPTY_DIRECTORY",
                        severity = ValidationSeverity.INFO,
                        path = directory,
                        message = "directory is empty",
                    ),
                )
            }
            children.filter { it.kind == dev.rotalexdev.anything.preview.vfs.VfsNodeKind.DIRECTORY }
                .forEach { visit(it.path) }
        }
        visit(root)
        return issues
    }

    public fun summarize(issues: List<ValidationIssue>): String {
        if (issues.isEmpty()) return "no issues"
        val counts = ValidationSeverity.entries.map { severity ->
            severity to issues.count { it.severity == severity }
        }.filter { it.second > 0 }
        return counts.joinToString(", ") { (severity, count) ->
            "$count ${severity.label}${if (count == 1) "" else "s"}"
        }
    }
}

/** Retention policy: age, count and total-size limits over a subtree. */
public data class RetentionPolicy(
    public val root: VPath = VPath.ROOT,
    public val maxAgeTicks: Long = -1,
    public val keepNewestPerDirectory: Int = -1,
    public val maxTotalBytes: Long = -1,
    public val glob: GlobSet = GlobSet.ALL,
    public val ignore: IgnoreRules = IgnoreRules.EMPTY,
)

/** One file selected for retention deletion, with the reason. */
public data class RetentionCandidate(public val path: VPath, public val sizeBytes: Long, public val reason: String)

/**
 * Computes retention plans from modified sequence numbers (the VFS logical
 * clock). Planning and applying are separate so callers can preview.
 */
public class RetentionPlanner(private val vfs: VirtualFileSystem) {
    public fun plan(policy: RetentionPolicy, nowTick: Long): List<RetentionCandidate> {
        val files = vfs.walk(policy.root).filter { stat ->
            policy.glob.matches(stat.path) && !policy.ignore.isIgnored(stat.path)
        }
        val candidates = LinkedHashMap<VPath, RetentionCandidate>()
        if (policy.maxAgeTicks >= 0) {
            for (stat in files) {
                if (nowTick - stat.modifiedSeq > policy.maxAgeTicks) {
                    candidates[stat.path] = RetentionCandidate(
                        stat.path,
                        stat.sizeBytes,
                        "older than ${policy.maxAgeTicks} ticks",
                    )
                }
            }
        }
        if (policy.keepNewestPerDirectory >= 0) {
            val byDirectory = files.groupBy { it.path.parent ?: VPath.ROOT }
            for ((directory, siblings) in byDirectory) {
                val sorted = siblings.sortedByDescending { it.modifiedSeq }
                for (stat in sorted.drop(policy.keepNewestPerDirectory)) {
                    candidates.putIfAbsent(
                        stat.path,
                        RetentionCandidate(
                            stat.path,
                            stat.sizeBytes,
                            "beyond newest ${policy.keepNewestPerDirectory} in $directory",
                        ),
                    )
                }
            }
        }
        if (policy.maxTotalBytes >= 0) {
            var total = files.sumOf { it.sizeBytes } -
                candidates.values.sumOf { it.sizeBytes }
            val oldestFirst = files
                .filter { it.path !in candidates }
                .sortedBy { it.modifiedSeq }
            for (stat in oldestFirst) {
                if (total <= policy.maxTotalBytes) break
                candidates[stat.path] = RetentionCandidate(
                    stat.path,
                    stat.sizeBytes,
                    "total size over ${ByteSizes.format(policy.maxTotalBytes)}",
                )
                total -= stat.sizeBytes
            }
        }
        return candidates.values.sortedBy { it.path.value }
    }

    /** Applies a plan; returns files actually deleted. */
    public fun apply(candidates: List<RetentionCandidate>): Int = candidates.count { vfs.delete(it.path) }

    public fun planAndApply(policy: RetentionPolicy, nowTick: Long): Int = apply(plan(policy, nowTick))
}

/** Aggregate over a group of files. */
public data class GroupStats(
    public val key: String,
    public val fileCount: Int,
    public val totalBytes: Long,
    public val largestBytes: Long,
) {
    public fun describe(): String = "$key: $fileCount files, ${ByteSizes.format(totalBytes)}"
}

/** Whole-tree summary. */
public data class TreeStats(
    public val fileCount: Int,
    public val totalBytes: Long,
    public val largestFile: VPath?,
    public val deepestPath: VPath?,
    public val textFiles: Int,
    public val binaryFiles: Int,
    public val emptyFiles: Int,
) {
    public fun describe(): String = "$fileCount files, ${ByteSizes.format(totalBytes)}, " +
        "$textFiles text, $binaryFiles binary, $emptyFiles empty"
}

/** Aggregate queries over a tree. */
public object VfsQueries {
    /** Groups files by normalized extension, largest group first. */
    public fun byExtension(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): List<GroupStats> =
        aggregate(vfs, root) { stat -> PathAlgebra.normalizedExtension(stat.path) }

    /** Groups files by MIME category, largest group first. */
    public fun byCategory(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): List<GroupStats> =
        aggregate(vfs, root) { stat -> MimeCatalog.categoryOf(stat.path).name }

    /** Groups files by top-level directory, largest group first. */
    public fun byTopLevel(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): List<GroupStats> =
        aggregate(vfs, root) { stat -> stat.path.segments.firstOrNull() ?: "" }

    /** Groups files by parent directory, largest group first. */
    public fun byParent(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): List<GroupStats> =
        aggregate(vfs, root) { stat -> (stat.path.parent ?: VPath.ROOT).value }

    /** Groups files by path depth, largest group first. */
    public fun byDepth(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): List<GroupStats> =
        aggregate(vfs, root) { stat -> stat.path.segments.size.toString() }

    /** Groups files by size bucket (empty/tiny/small/medium/large/huge), largest group first. */
    public fun bySizeBucket(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): List<GroupStats> =
        aggregate(vfs, root) { stat -> sizeBucket(stat.sizeBytes) }

    /** Groups files by first letter of the name, largest group first. */
    public fun byFirstLetter(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): List<GroupStats> =
        aggregate(vfs, root) { stat -> stat.path.name.firstOrNull()?.lowercase() ?: "" }

    /** Groups files into hidden vs visible, largest group first. */
    public fun byHidden(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): List<GroupStats> =
        aggregate(vfs, root) { stat -> if (PathAlgebra.isHidden(stat.path)) "hidden" else "visible" }

    public fun aggregate(
        vfs: VirtualFileSystem,
        root: VPath = VPath.ROOT,
        keyOf: (dev.rotalexdev.anything.preview.vfs.VfsStat) -> String,
    ): List<GroupStats> = vfs.walk(root)
        .groupBy(keyOf)
        .map { (key, files) ->
            GroupStats(
                key = key,
                fileCount = files.size,
                totalBytes = files.sumOf { it.sizeBytes },
                largestBytes = files.maxOfOrNull { it.sizeBytes } ?: 0,
            )
        }
        .sortedByDescending { it.totalBytes }

    public fun sizeBucket(sizeBytes: Long): String = when {
        sizeBytes == 0L -> "empty"
        sizeBytes < 1024 -> "tiny"
        sizeBytes < 64 * 1024 -> "small"
        sizeBytes < 1024 * 1024 -> "medium"
        sizeBytes < 16L * 1024 * 1024 -> "large"
        else -> "huge"
    }

    public fun stats(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): TreeStats {
        val files = vfs.walk(root)
        return TreeStats(
            fileCount = files.size,
            totalBytes = files.sumOf { it.sizeBytes },
            largestFile = files.maxByOrNull { it.sizeBytes }?.path,
            deepestPath = files.maxByOrNull { it.path.segments.size }?.path,
            textFiles = files.count { MimeCatalog.isTextLike(it.path) },
            binaryFiles = files.count { !MimeCatalog.isTextLike(it.path) },
            emptyFiles = files.count { it.sizeBytes == 0L },
        )
    }

    /** `du`-style lines: size and path for each top-level entry. */
    public fun diskUsage(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): List<String> =
        byTopLevel(vfs, root).map { group ->
            "${ByteSizes.format(group.totalBytes)}\t${group.key}"
        }

    /** ASCII tree rendering with sizes, for logs and previews. */
    public fun renderTree(vfs: VirtualFileSystem, root: VPath = VPath.ROOT, maxDepth: Int = 6): String {
        val out = StringBuilder()
        out.append(root.value).append('\n')
        fun visit(directory: VPath, prefix: String, depth: Int) {
            if (depth > maxDepth) return
            val children = vfs.list(directory)
            children.forEachIndexed { index, stat ->
                val last = index == children.size - 1
                out.append(prefix)
                out.append(if (last) "└── " else "├── ")
                out.append(stat.path.name)
                if (stat.kind == dev.rotalexdev.anything.preview.vfs.VfsNodeKind.FILE) {
                    out.append(" (").append(ByteSizes.format(stat.sizeBytes)).append(')')
                }
                out.append('\n')
                if (stat.kind == dev.rotalexdev.anything.preview.vfs.VfsNodeKind.DIRECTORY) {
                    visit(stat.path, prefix + if (last) "    " else "│   ", depth + 1)
                }
            }
        }
        visit(root, "", 1)
        return out.toString().trimEnd()
    }

    /** Files modified after [seq], oldest first. */
    public fun modifiedSince(vfs: VirtualFileSystem, seq: Long, root: VPath = VPath.ROOT): List<VPath> = vfs.walk(root)
        .filter { it.modifiedSeq > seq }
        .sortedBy { it.modifiedSeq }
        .map { it.path }

    /** Largest [limit] files under [root]. */
    public fun largest(
        vfs: VirtualFileSystem,
        root: VPath = VPath.ROOT,
        limit: Int = 20,
    ): List<dev.rotalexdev.anything.preview.vfs.VfsStat> = vfs.walk(root).sortedByDescending { it.sizeBytes }.take(limit)

    /** Empty files under [root]. */
    public fun emptyFiles(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): List<VPath> =
        vfs.walk(root).filter { it.sizeBytes == 0L }.map { it.path }
}
