package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.GlobPattern
import dev.rotalexdev.anything.preview.vfs.VPath

/**
 * Path algebra over [VPath]: ancestry, relativization, renaming, grouping,
 * name validation and URI conversion. Pure functions only; nothing here
 * touches a backend, so sync plans, watchers and queries can share them.
 */
// Pure-function facade: many small path operations by design.
@Suppress("TooManyFunctions")
public object PathAlgebra {
    public const val MAX_NAME_LENGTH: Int = 255

    private val WINDOWS_RESERVED: Set<String> = setOf("CON", "PRN", "AUX", "NUL")

    private val BACKUP_SUFFIXES: List<String> =
        listOf(".bak", ".tmp", ".temp", ".swp", ".swo", ".orig", ".rej", ".old")

    private val GENERATED_DIRS: Set<String> = setOf(
        ".git", ".hg", ".svn", ".idea", ".gradle", "build", "out", "target",
        "node_modules", "__pycache__", ".cxx", "captures", ".externalNativeBuild",
    )

    /**
     * Depth of [path]: root is 0, `/a` is 1, `/a/b` is 2.
     */
    public fun depth(path: VPath): Int = path.segments.size

    /**
     * True when [path] is the root.
     */
    public fun isRoot(path: VPath): Boolean = path == VPath.ROOT

    /**
     * True when [path] sits directly under the root.
     */
    public fun isTopLevel(path: VPath): Boolean = path.segments.size == 1

    /**
     * File name without its last extension: `main.xml` becomes `main`.
     */
    public fun baseName(path: VPath): String {
        val name = path.name
        val dot = name.lastIndexOf('.')
        return if (dot <= 0) name else name.substring(0, dot)
    }

    /**
     * All extensions of a compound name: `a.tar.gz` gives `[tar, gz]`.
     */
    public fun extensions(path: VPath): List<String> {
        val name = path.name
        val firstDot = name.indexOf('.')
        if (firstDot <= 0) return emptyList()
        return name.substring(firstDot + 1).split('.').filter { it.isNotEmpty() }
    }

    /**
     * True when the name starts with a dot and is not `.` or `..`.
     */
    public fun isHidden(path: VPath): Boolean = path.name.length > 1 && path.name.startsWith(".")

    /**
     * True when any segment of [path] is hidden.
     */
    public fun hasHiddenSegment(path: VPath): Boolean = path.segments.any { it.length > 1 && it.startsWith(".") }

    /**
     * Replaces the extension, or appends one when the name has none. Empty [extension] strips it.
     */
    public fun withExtension(path: VPath, extension: String): VPath {
        val parent = path.parent ?: VPath.ROOT
        val base = baseName(path)
        val name = if (extension.isEmpty()) base else "$base.${extension.trimStart('.')}"
        return parent.child(name)
    }

    /**
     * Adds a suffix before the extension: `main.xml` + `-copy` becomes `main-copy.xml`.
     */
    public fun withNameSuffix(path: VPath, suffix: String): VPath {
        val parent = path.parent ?: VPath.ROOT
        val ext = path.extension
        val name = if (ext.isEmpty()) path.name + suffix else "${baseName(path)}$suffix.$ext"
        return parent.child(name)
    }

    /**
     * Renames the last segment, keeping the parent.
     */
    public fun renamed(path: VPath, newName: String): VPath = (path.parent ?: VPath.ROOT).child(newName)

    /**
     * Ancestors of [path], nearest first, excluding [path] itself, including root.
     */
    public fun ancestors(path: VPath): List<VPath> {
        val result = ArrayList<VPath>()
        var cursor = path.parent
        while (cursor != null) {
            result.add(cursor)
            cursor = cursor.parent
        }
        return result
    }

    /**
     * Ancestors root-first, the order directories are created in.
     */
    public fun ancestorsRootFirst(path: VPath): List<VPath> = ancestors(path).asReversed()

    /**
     * True when [ancestor] is [path] itself or a proper ancestor of it.
     */
    public fun isSelfOrAncestor(ancestor: VPath, path: VPath): Boolean = ancestor == path || ancestor.isAncestorOf(path)

    /**
     * Longest common ancestor of [a] and [b]; root when they share nothing else.
     */
    public fun commonAncestor(a: VPath, b: VPath): VPath {
        val aSegs = a.segments
        val bSegs = b.segments
        var common = 0
        while (common < aSegs.size && common < bSegs.size && aSegs[common] == bSegs[common]) {
            common++
        }
        if (common == 0) return VPath.ROOT
        return VPath.of("/" + aSegs.take(common).joinToString("/"))
    }

    /**
     * Longest common ancestor of all [paths]; root for an empty list.
     */
    public fun commonAncestorOf(paths: List<VPath>): VPath {
        if (paths.isEmpty()) return VPath.ROOT
        return paths.reduce { acc, path -> commonAncestor(acc, path) }
    }

    /**
     * Path of [target] relative to directory [from], using `..` segments as needed.
     */
    public fun relativize(from: VPath, target: VPath): String {
        val common = commonAncestor(from, target)
        val ups = from.segments.size - common.segments.size
        val down = target.segments.drop(common.segments.size)
        val parts = List(ups) { ".." } + down
        return if (parts.isEmpty()) "." else parts.joinToString("/")
    }

    /**
     * Segments of [path] below [ancestor]; empty when [path] is not under it.
     */
    public fun relativeSegments(ancestor: VPath, path: VPath): List<String> {
        if (!isSelfOrAncestor(ancestor, path)) return emptyList()
        return path.segments.drop(ancestor.segments.size)
    }

    /**
     * Joins [segments] under [base], rejecting blank or separator-bearing segments.
     */
    public fun join(base: VPath, segments: List<String>): VPath {
        var result = base
        for (segment in segments) result = result.child(segment)
        return result
    }

    /**
     * True when [path] is under any of [roots] (or equal to one).
     */
    public fun isUnderAny(path: VPath, roots: List<VPath>): Boolean = roots.any { isSelfOrAncestor(it, path) }

    /**
     * The first root in [roots] that contains [path], or null.
     */
    public fun containingRoot(path: VPath, roots: List<VPath>): VPath? =
        roots.firstOrNull { isSelfOrAncestor(it, path) }

    /**
     * Re-roots [path] from [oldRoot] under [newRoot]; null when not under [oldRoot].
     */
    public fun reroot(path: VPath, oldRoot: VPath, newRoot: VPath): VPath? {
        if (!isSelfOrAncestor(oldRoot, path)) return null
        return join(newRoot, relativeSegments(oldRoot, path))
    }

    /**
     * Strips the [prefix] from [path]; null when [path] is not under it.
     */
    public fun stripPrefix(prefix: VPath, path: VPath): VPath? {
        if (!isSelfOrAncestor(prefix, path)) return null
        val rest = relativeSegments(prefix, path)
        return if (rest.isEmpty()) VPath.ROOT else VPath.of("/" + rest.joinToString("/"))
    }

    /**
     * True when [a] and [b] overlap: one contains the other.
     */
    public fun overlaps(a: VPath, b: VPath): Boolean = isSelfOrAncestor(a, b) || isSelfOrAncestor(b, a)

    /**
     * Sorts [paths] so parents always come before their children.
     */
    public fun parentsFirst(paths: List<VPath>): List<VPath> =
        paths.sortedWith(compareBy<VPath> { it.segments.size }.thenBy { it.value })

    /**
     * Sorts [paths] so children come before parents; the safe deletion order.
     */
    public fun childrenFirst(paths: List<VPath>): List<VPath> =
        paths.sortedWith(compareByDescending<VPath> { it.segments.size }.thenBy { it.value })

    /**
     * Removes paths already covered by an ancestor also present in [paths].
     */
    public fun minimalCover(paths: List<VPath>): List<VPath> {
        val sorted = parentsFirst(paths.distinct())
        val kept = ArrayList<VPath>()
        for (path in sorted) {
            if (kept.none { isSelfOrAncestor(it, path) }) kept.add(path)
        }
        return kept
    }

    /**
     * Every intermediate directory needed to create [path], root-first.
     */
    public fun directoriesToCreate(path: VPath): List<VPath> = ancestorsRootFirst(path).filter { it != VPath.ROOT }

    /**
     * Validates a single file [name]: non-blank, no separators, no NUL, not `.`/`..`.
     */
    public fun isValidName(name: String): Boolean {
        if (name.isBlank() || name == "." || name == "..") return false
        if (name.length > MAX_NAME_LENGTH) return false
        return name.none { it == '/' || it == '\\' || it.code < 32 }
    }

    /**
     * Why [name] is invalid, or null when it is fine. For user-facing messages.
     */
    public fun nameProblem(name: String): String? = when {
        name.isBlank() -> "name is blank"
        name == "." || name == ".." -> "name must not be '.' or '..'"
        '/' in name -> "name must not contain '/'"
        '\\' in name -> "name must not contain '\\'"
        name.length > MAX_NAME_LENGTH -> "name longer than $MAX_NAME_LENGTH chars"
        name.any { it.code < 32 } -> "name contains control characters"
        name.endsWith('.') -> "name must not end with '.'"
        name.endsWith(' ') -> "name must not end with a space"
        else -> null
    }

    /**
     * Sanitizes [name] into a valid file name, replacing illegal characters with `_`.
     */
    public fun sanitizeName(name: String): String {
        val cleaned = name.map { ch ->
            if (ch == '/' || ch == '\\' || ch.code < 32) '_' else ch
        }.joinToString("").trim().trimEnd('.')
        return cleaned.ifEmpty { "unnamed" }.take(MAX_NAME_LENGTH)
    }

    /**
     * True for Windows reserved device names (`CON`, `PRN`, `AUX`, `NUL`, `COM1`...).
     */
    public fun isWindowsReservedName(name: String): Boolean {
        val stem = name.substringBefore('.').uppercase()
        if (stem in WINDOWS_RESERVED) return true
        return stem.length == 4 &&
            (stem.startsWith("COM") || stem.startsWith("LPT")) &&
            stem[3] in '1'..'9'
    }

    /**
     * Converts a Windows-style path (`a\\b\\c`) to a normalized [VPath].
     */
    public fun fromWindowsPath(raw: String): VPath {
        val withoutDrive = if (raw.length >= 2 && raw[1] == ':') raw.drop(2) else raw
        return VPath.of(withoutDrive.replace('\\', '/'))
    }

    /**
     * Renders [path] with backslash separators, for Windows-facing messages.
     */
    public fun toWindowsPath(path: VPath): String = path.value.replace('/', '\\')

    /**
     * Percent-encodes [path] for use in a URI, keeping `/` separators.
     */
    public fun uriEncode(path: VPath): String {
        val out = StringBuilder()
        for (byte in path.value.encodeToByteArray()) {
            val ch = byte.toInt().toChar()
            if (ch.isLetterOrDigit() || ch in "-._~/") {
                out.append(ch)
            } else {
                out.append('%')
                out.append((byte.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
            }
        }
        return out.toString()
    }

    /**
     * Decodes a percent-encoded URI path back into a [VPath].
     */
    public fun uriDecode(encoded: String): VPath {
        val bytes = ArrayList<Byte>()
        var i = 0
        while (i < encoded.length) {
            if (encoded[i] == '%' && i + 2 < encoded.length) {
                bytes.add(encoded.substring(i + 1, i + 3).toInt(16).toByte())
                i += 3
            } else {
                encoded[i].toString().encodeToByteArray().forEach { bytes.add(it) }
                i++
            }
        }
        return VPath.of(bytes.toByteArray().decodeToString())
    }

    /**
     * `file://` URI for [path].
     */
    public fun toFileUri(path: VPath): String = "file://" + uriEncode(path)

    /**
     * Parses a `file://` URI (with optional authority) into a [VPath].
     */
    public fun fromFileUri(uri: String): VPath {
        require(uri.startsWith("file://")) { "not a file URI: $uri" }
        val rest = uri.removePrefix("file://")
        val pathPart = if (rest.startsWith("/")) rest else "/" + rest.substringAfter('/', "")
        return uriDecode(pathPart)
    }

    /**
     * True when [path] has one of [extensions] (case-insensitive, dot optional).
     */
    public fun hasExtension(path: VPath, extensions: Set<String>): Boolean {
        val ext = path.extension.lowercase()
        return extensions.any { it.trimStart('.').lowercase() == ext }
    }

    /**
     * Lowercased extension without dot; empty when there is none.
     */
    public fun normalizedExtension(path: VPath): String = path.extension.lowercase()

    /**
     * Groups [paths] by normalized extension, each group sorted by path.
     */
    public fun groupByExtension(paths: List<VPath>): Map<String, List<VPath>> =
        paths.groupBy { normalizedExtension(it) }

    /**
     * Groups [paths] by their parent directory.
     */
    public fun groupByParent(paths: List<VPath>): Map<VPath, List<VPath>> = paths.groupBy { it.parent ?: VPath.ROOT }

    /**
     * Groups [paths] by depth.
     */
    public fun groupByDepth(paths: List<VPath>): Map<Int, List<VPath>> = paths.groupBy { it.segments.size }

    /**
     * Groups [paths] by top-level segment; root itself groups under the empty key.
     */
    public fun groupByTopLevel(paths: List<VPath>): Map<String, List<VPath>> = paths.groupBy {
        it.segments.firstOrNull()
            ?: ""
    }

    /**
     * Longest path in [paths] by string length, or null when empty.
     */
    public fun longest(paths: List<VPath>): VPath? = paths.maxByOrNull { it.value.length }

    /**
     * Deepest path in [paths], or null when empty.
     */
    public fun deepest(paths: List<VPath>): VPath? = paths.maxByOrNull { it.segments.size }

    /**
     * True when every path in [paths] is under [root].
     */
    public fun allUnder(paths: List<VPath>, root: VPath): Boolean = paths.all { isSelfOrAncestor(root, it) }

    /**
     * Paths in [paths] that are not under [root].
     */
    public fun escaping(paths: List<VPath>, root: VPath): List<VPath> = paths.filter { !isSelfOrAncestor(root, it) }

    /**
     * Case-folded form used for case-insensitive comparisons.
     */
    public fun foldCase(path: VPath): String = path.value.lowercase()

    /**
     * True when [a] and [b] are equal ignoring case.
     */
    public fun equalsIgnoreCase(a: VPath, b: VPath): Boolean = foldCase(a) == foldCase(b)

    /**
     * Finds case-insensitive collisions: groups of paths differing only by case.
     */
    public fun caseCollisions(paths: List<VPath>): List<List<VPath>> = paths.groupBy { foldCase(it) }.values
        .filter { group -> group.distinct().size > 1 }
        .map { it.distinct().sortedBy { path -> path.value } }

    /**
     * Next free name in [existing] for [desired], appending ` (2)`, ` (3)`... before the extension.
     */
    public fun deduplicateName(desired: VPath, existing: Set<VPath>): VPath {
        if (desired !in existing) return desired
        var counter = 2
        while (true) {
            val candidate = withNameSuffix(desired, " ($counter)")
            if (candidate !in existing) return candidate
            counter++
        }
    }

    /**
     * Numbered sibling: `frame-001.png` style, zero-padded to [width].
     */
    public fun numberedSibling(path: VPath, index: Int, width: Int = 3): VPath {
        require(index >= 0) { "index must be >= 0" }
        return withNameSuffix(path, "-" + index.toString().padStart(width, '0'))
    }

    /**
     * Timestamped sibling using a logical [tick]: `main@42.xml`.
     */
    public fun tickedSibling(path: VPath, tick: Long): VPath = withNameSuffix(path, "@$tick")

    /**
     * True when the name looks like a backup/temp file (`~`, `.bak`, `.tmp`, `.swp`, `#...#`).
     */
    public fun isBackupName(path: VPath): Boolean {
        val name = path.name.lowercase()
        if (name.endsWith("~") || (name.startsWith("#") && name.endsWith("#"))) return true
        return BACKUP_SUFFIXES.any { name.endsWith(it) }
    }

    /**
     * True when any segment is a well-known VCS or build directory.
     */
    public fun isInGeneratedDir(path: VPath): Boolean = path.segments.any { it in GENERATED_DIRS }

    /**
     * Truncates [path] for display to at most [maxLength] chars, keeping head and tail.
     */
    public fun abbreviate(path: VPath, maxLength: Int = 48): String {
        require(maxLength >= 8) { "maxLength must be >= 8" }
        val text = path.value
        if (text.length <= maxLength) return text
        val keep = (maxLength - 3) / 2
        return text.take(keep) + "..." + text.takeLast(maxLength - 3 - keep)
    }

    /**
     * Breadcrumb segments with their cumulative paths, for navigation UI.
     */
    public fun breadcrumbs(path: VPath): List<Pair<String, VPath>> {
        val result = ArrayList<Pair<String, VPath>>()
        var cursor = VPath.ROOT
        for (segment in path.segments) {
            cursor = cursor.child(segment)
            result.add(segment to cursor)
        }
        return result
    }

    /**
     * True when [path] matches a simple `*`/`?` wildcard against its full string form.
     */
    public fun wildcardMatch(pattern: String, path: VPath): Boolean = GlobPattern(pattern).matches(path)

    /**
     * Sibling of [path] with [name] in the same directory.
     */
    public fun sibling(path: VPath, name: String): VPath = (path.parent ?: VPath.ROOT).child(name)

    /**
     * All siblings implied by [names] in the directory of [path].
     */
    public fun siblings(path: VPath, names: List<String>): List<VPath> = names.map { sibling(path, it) }

    /**
     * True when [path] is a direct child of [parent].
     */
    public fun isChildOf(path: VPath, parent: VPath): Boolean = path.parent == parent

    /**
     * Direct children of [parent] among [paths].
     */
    public fun childrenOf(paths: List<VPath>, parent: VPath): List<VPath> = paths.filter { it.parent == parent }

    /**
     * Paths under [root] at exactly [depth] segments below it.
     */
    public fun atDepthBelow(paths: List<VPath>, root: VPath, depth: Int): List<VPath> = paths.filter {
        isSelfOrAncestor(root, it) &&
            it.segments.size == root.segments.size + depth
    }
}

/** Depth of this path; see [PathAlgebra.depth]. */
public val VPath.depth: Int get() = segments.size

/** True when this path is hidden (dot-file); see [PathAlgebra.isHidden]. */
public val VPath.isHidden: Boolean get() = PathAlgebra.isHidden(this)

/** Name without extension; see [PathAlgebra.baseName]. */
public val VPath.baseName: String get() = PathAlgebra.baseName(this)

/** This path with a different extension; see [PathAlgebra.withExtension]. */
public fun VPath.withExtension(extension: String): VPath = PathAlgebra.withExtension(this, extension)

/** Relative reference from this directory to [target]. */
public fun VPath.relativeTo(target: VPath): String = PathAlgebra.relativize(this, target)

/** True when this path is [other] or an ancestor of it. */
public fun VPath.containsPath(other: VPath): Boolean = PathAlgebra.isSelfOrAncestor(this, other)
