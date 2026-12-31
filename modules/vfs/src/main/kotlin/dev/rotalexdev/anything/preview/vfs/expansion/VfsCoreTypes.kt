package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VfsNodeKind

/*
 * Expansion of API 09 (VFS): shared value types for the backends, overlays,
 * watchers, sync engine and DSL in this package. Everything here is a plain
 * value or a tiny deterministic helper; no wall-clock time is ever read, so
 * tests and previews stay reproducible. Logical time comes from
 * [LogicalClock], which callers advance explicitly.
 */

/**
 * One operation a backend can perform; used by audit, metrics, rate limiting and ACL checks.
 */
public enum class VfsOperation(public val label: String, public val mutating: Boolean) {
    READ("read", false),
    WRITE("write", true),
    APPEND("append", true),
    DELETE("delete", true),
    MOVE("move", true),
    COPY("copy", true),
    MKDIR("mkdir", true),
    LIST("list", false),
    STAT("stat", false),
    WATCH("watch", false),
    SNAPSHOT("snapshot", false),
    RESTORE("restore", true),
    LOCK("lock", true),
    UNLOCK("unlock", true),
    SYNC("sync", true),
    SEARCH("search", false),
    ;

    public companion object {
        /** Operations that change stored content. */
        public val MUTATING: List<VfsOperation> = entries.filter { it.mutating }

        /** Operations that never change stored content. */
        public val READ_ONLY: List<VfsOperation> = entries.filter { !it.mutating }

        /** Parses [label] case-insensitively, or null when unknown. */
        public fun fromLabel(label: String): VfsOperation? =
            entries.firstOrNull { it.label.equals(label, ignoreCase = true) }
    }
}

/**
 * Classification of VFS failures, so callers can react without parsing messages.
 */
public enum class VfsErrorKind(public val description: String, public val retryable: Boolean) {
    NOT_FOUND("path does not exist", false),
    ALREADY_EXISTS("path already exists", false),
    NOT_A_FILE("path is not a file", false),
    NOT_A_DIRECTORY("path is not a directory", false),
    PERMISSION_DENIED("permission denied", false),
    QUOTA_EXCEEDED("quota exceeded", false),
    FILE_TOO_LARGE("file too large", false),
    LOCKED("path is locked", true),
    CONFLICT("conflicting change", false),
    CORRUPT("stored data is corrupt", false),
    UNSUPPORTED("operation not supported by backend", false),
    RATE_LIMITED("rate limit exceeded", true),
    CIRCUIT_OPEN("circuit breaker is open", true),
    INVALID_PATH("invalid path", false),
    INVALID_NAME("invalid file name", false),
    READ_ONLY("backend is read-only", false),
    TIMEOUT("operation timed out", true),
    IO("underlying storage failure", true),
}

/**
 * A structured VFS failure: kind for logic, message for humans, path for context.
 */
public data class VfsFailure(
    public val kind: VfsErrorKind,
    public val path: VPath?,
    public val message: String,
    public val operation: VfsOperation? = null,
) {
    init {
        require(message.isNotBlank()) { "VfsFailure message must not be blank" }
    }

    public val retryable: Boolean get() = kind.retryable

    override fun toString(): String = "VfsFailure(${kind.name} ${path ?: "-"}: $message)"
}

/**
 * Result of a VFS operation that can fail without throwing; used by sync, batch and query APIs.
 */
public sealed interface VfsResult<out T> {
    public data class Success<T>(public val value: T) : VfsResult<T>

    public data class Failure(public val failure: VfsFailure) : VfsResult<Nothing>

    public val isSuccess: Boolean get() = this is Success

    public val isFailure: Boolean get() = this is Failure

    public fun getOrNull(): T? = (this as? Success)?.value

    public fun failureOrNull(): VfsFailure? = (this as? Failure)?.failure

    public fun getOrElse(default: (VfsFailure) -> @UnsafeVariance T): T = when (this) {
        is Success -> value
        is Failure -> default(failure)
    }

    public fun <R> map(transform: (T) -> R): VfsResult<R> = when (this) {
        is Success -> Success(transform(value))
        is Failure -> this
    }

    public fun <R> flatMap(transform: (T) -> VfsResult<R>): VfsResult<R> = when (this) {
        is Success -> transform(value)
        is Failure -> this
    }

    public fun onSuccess(action: (T) -> Unit): VfsResult<T> {
        if (this is Success) action(value)
        return this
    }

    public fun onFailure(action: (VfsFailure) -> Unit): VfsResult<T> {
        if (this is Failure) action(failure)
        return this
    }

    public companion object {
        public fun <T> success(value: T): VfsResult<T> = Success(value)

        public fun failure(
            kind: VfsErrorKind,
            path: VPath?,
            message: String,
            operation: VfsOperation? = null,
        ): VfsResult<Nothing> = Failure(VfsFailure(kind, path, message, operation))
    }
}

/**
 * Deterministic logical clock. Backends that need timestamps (trash, versions, locks,
 * rate limits, retention) take ticks from here instead of the wall clock.
 */
public class LogicalClock(startTick: Long = 0) {
    private var tick: Long = startTick

    init {
        require(startTick >= 0) { "startTick must be >= 0" }
    }

    public fun now(): Long = synchronized(this) { tick }

    public fun tick(step: Long = 1): Long {
        require(step >= 1) { "step must be >= 1" }
        return synchronized(this) {
            tick += step
            tick
        }
    }

    public fun advanceTo(target: Long): Long = synchronized(this) {
        if (target > tick) tick = target
        tick
    }

    public fun elapsedSince(earlier: Long): Long = now() - earlier

    public fun isOlderThan(tickValue: Long, maxAge: Long): Boolean = now() - tickValue > maxAge

    override fun toString(): String = "LogicalClock(tick=${now()})"
}

/**
 * POSIX-style permission bits for one principal class (owner, group or other is
 * modelled by storing three of these in [NodeMetadata]).
 */
public data class PermissionBits(
    public val read: Boolean = true,
    public val write: Boolean = true,
    public val execute: Boolean = false,
) {
    public val octalDigit: Int
        get() = (if (read) 4 else 0) + (if (write) 2 else 0) + (if (execute) 1 else 0)

    public fun allows(operation: VfsOperation): Boolean = when (operation) {
        VfsOperation.READ, VfsOperation.LIST, VfsOperation.STAT,
        VfsOperation.WATCH, VfsOperation.SNAPSHOT, VfsOperation.SEARCH,
        -> read
        VfsOperation.MKDIR -> write && execute
        else -> write
    }

    public operator fun plus(other: PermissionBits): PermissionBits = PermissionBits(
        read = read || other.read,
        write = write || other.write,
        execute = execute || other.execute,
    )

    public operator fun minus(other: PermissionBits): PermissionBits = PermissionBits(
        read = read && !other.read,
        write = write && !other.write,
        execute = execute && !other.execute,
    )

    public infix fun intersect(other: PermissionBits): PermissionBits = PermissionBits(
        read = read && other.read,
        write = write && other.write,
        execute = execute && other.execute,
    )

    public fun symbolic(): String = (if (read) "r" else "-") + (if (write) "w" else "-") + (if (execute) "x" else "-")

    public companion object {
        public val NONE: PermissionBits = PermissionBits(false, false, false)
        public val READ_ONLY: PermissionBits = PermissionBits(true, false, false)
        public val READ_WRITE: PermissionBits = PermissionBits(true, true, false)
        public val ALL: PermissionBits = PermissionBits(true, true, true)
        public val DIRECTORY_DEFAULT: PermissionBits = PermissionBits(true, true, true)

        public fun fromOctalDigit(digit: Int): PermissionBits {
            require(digit in 0..7) { "octal digit must be 0..7: $digit" }
            return PermissionBits(digit and 4 != 0, digit and 2 != 0, digit and 1 != 0)
        }

        public fun parseSymbolic(text: String): PermissionBits {
            require(text.length == 3) { "symbolic permissions need 3 chars: '$text'" }
            return PermissionBits(text[0] == 'r', text[1] == 'w', text[2] == 'x')
        }
    }
}

/**
 * Who is acting on the VFS, for ACL and audit purposes.
 */
public enum class PrincipalKind(public val label: String) {
    USER("user"),
    GROUP("group"),
    SERVICE("service"),
    SYSTEM("system"),
    ANONYMOUS("anonymous"),
}

/**
 * An actor identity plus the groups it belongs to.
 */
public data class Principal(
    public val id: String,
    public val kind: PrincipalKind = PrincipalKind.USER,
    public val groups: Set<String> = emptySet(),
) {
    init {
        require(id.isNotBlank()) { "Principal id must not be blank" }
    }

    public fun inGroup(group: String): Boolean = group in groups

    public val isSystem: Boolean get() = kind == PrincipalKind.SYSTEM

    public companion object {
        public val SYSTEM: Principal = Principal("system", PrincipalKind.SYSTEM)
        public val ANONYMOUS: Principal = Principal("anonymous", PrincipalKind.ANONYMOUS)
    }
}

/**
 * Metadata sidecar for one node: ownership, permission bits and logical timestamps.
 * Extended attributes live in [MetadataStore] so this stays a small value.
 */
public data class NodeMetadata(
    public val path: VPath,
    public val kind: VfsNodeKind,
    public val sizeBytes: Long = 0,
    public val modifiedTick: Long = 0,
    public val createdTick: Long = 0,
    public val owner: String = "system",
    public val group: String = "system",
    public val ownerBits: PermissionBits = PermissionBits.READ_WRITE,
    public val groupBits: PermissionBits = PermissionBits.READ_ONLY,
    public val otherBits: PermissionBits = PermissionBits.NONE,
) {
    init {
        require(sizeBytes >= 0) { "sizeBytes must be >= 0" }
    }

    public val isFile: Boolean get() = kind == VfsNodeKind.FILE

    public val isDirectory: Boolean get() = kind == VfsNodeKind.DIRECTORY

    /** Octal mode string such as `644` or `755`. */
    public fun octalMode(): String = "${ownerBits.octalDigit}${groupBits.octalDigit}${otherBits.octalDigit}"

    /** Symbolic mode string such as `rw-r--r--`. */
    public fun symbolicMode(): String = ownerBits.symbolic() + groupBits.symbolic() + otherBits.symbolic()

    /** Effective bits for [principal]: owner wins, then group, then other. */
    public fun bitsFor(principal: Principal): PermissionBits = when {
        principal.isSystem -> PermissionBits.ALL
        principal.id == owner -> ownerBits
        group in principal.groups -> groupBits
        else -> otherBits
    }

    public fun can(principal: Principal, operation: VfsOperation): Boolean = bitsFor(principal).allows(operation)

    public fun withMode(octal: String): NodeMetadata {
        require(octal.length == 3 && octal.all { it in '0'..'7' }) {
            "octal mode must be 3 digits 0..7: '$octal'"
        }
        return copy(
            ownerBits = PermissionBits.fromOctalDigit(octal[0] - '0'),
            groupBits = PermissionBits.fromOctalDigit(octal[1] - '0'),
            otherBits = PermissionBits.fromOctalDigit(octal[2] - '0'),
        )
    }

    public companion object {
        public fun file(path: VPath, sizeBytes: Long, tick: Long): NodeMetadata =
            NodeMetadata(path, VfsNodeKind.FILE, sizeBytes, tick, tick)

        public fun directory(path: VPath, tick: Long): NodeMetadata = NodeMetadata(
            path = path,
            kind = VfsNodeKind.DIRECTORY,
            modifiedTick = tick,
            createdTick = tick,
            ownerBits = PermissionBits.DIRECTORY_DEFAULT,
            groupBits = PermissionBits(true, false, true),
            otherBits = PermissionBits(true, false, true),
        )
    }
}

/**
 * Sidecar store for [NodeMetadata] and extended attributes (xattrs). Backends keep
 * content; this keeps everything about the content.
 */
public class MetadataStore {
    private val lock = Any()
    private val metadata = HashMap<VPath, NodeMetadata>()
    private val xattrs = HashMap<VPath, MutableMap<String, String>>()

    public fun put(value: NodeMetadata) {
        synchronized(lock) { metadata[value.path] = value }
    }

    public fun get(path: VPath): NodeMetadata? = synchronized(lock) { metadata[path] }

    public fun remove(path: VPath): NodeMetadata? = synchronized(lock) {
        xattrs.remove(path)
        metadata.remove(path)
    }

    public fun removeSubtree(root: VPath): Int = synchronized(lock) {
        val victims = metadata.keys.filter { it == root || root.isAncestorOf(it) }
        victims.forEach {
            metadata.remove(it)
            xattrs.remove(it)
        }
        victims.size
    }

    public fun move(from: VPath, to: VPath) {
        synchronized(lock) {
            val affected = metadata.keys.filter { it == from || from.isAncestorOf(it) }
            for (old in affected) {
                val value = metadata.remove(old) ?: continue
                val target = VPath.of(to.value + old.value.removePrefix(from.value))
                metadata[target] = value.copy(path = target)
                xattrs.remove(old)?.let { xattrs[target] = it }
            }
        }
    }

    public fun setXattr(path: VPath, name: String, value: String) {
        require(name.isNotBlank()) { "xattr name must not be blank" }
        synchronized(lock) { xattrs.getOrPut(path) { HashMap() }[name] = value }
    }

    public fun getXattr(path: VPath, name: String): String? = synchronized(lock) { xattrs[path]?.get(name) }

    public fun removeXattr(path: VPath, name: String): String? = synchronized(lock) { xattrs[path]?.remove(name) }

    public fun xattrsOf(path: VPath): Map<String, String> = synchronized(lock) { xattrs[path]?.toMap() ?: emptyMap() }

    public fun pathsWithXattr(name: String, value: String? = null): List<VPath> = synchronized(lock) {
        xattrs.entries
            .filter { (_, attrs) -> attrs.containsKey(name) && (value == null || attrs[name] == value) }
            .map { it.key }
            .sortedBy { it.value }
    }

    public fun all(): List<NodeMetadata> = synchronized(lock) { metadata.values.sortedBy { it.path.value } }

    public fun under(root: VPath): List<NodeMetadata> = all().filter {
        it.path == root || root.isAncestorOf(it.path)
    }

    public val size: Int get() = synchronized(lock) { metadata.size }

    public fun clear() {
        synchronized(lock) {
            metadata.clear()
            xattrs.clear()
        }
    }
}

/**
 * What a backend can do, so generic tooling can degrade gracefully instead of failing.
 */
public data class VfsCapabilities(
    public val readOnly: Boolean = false,
    public val supportsWatch: Boolean = true,
    public val supportsMove: Boolean = true,
    public val supportsDirectories: Boolean = true,
    public val supportsXattrs: Boolean = false,
    public val supportsLocking: Boolean = false,
    public val supportsVersioning: Boolean = false,
    public val maxFileSizeBytes: Long = Long.MAX_VALUE,
    public val maxPathLength: Int = 4096,
    public val caseSensitive: Boolean = true,
) {
    init {
        require(maxFileSizeBytes >= 0) { "maxFileSizeBytes must be >= 0" }
        require(maxPathLength >= 1) { "maxPathLength must be >= 1" }
    }

    public fun checkWrite(path: VPath, sizeBytes: Long): VfsFailure? = when {
        readOnly -> VfsFailure(VfsErrorKind.READ_ONLY, path, "backend is read-only", VfsOperation.WRITE)
        sizeBytes > maxFileSizeBytes -> VfsFailure(
            VfsErrorKind.FILE_TOO_LARGE,
            path,
            "file of $sizeBytes bytes exceeds limit $maxFileSizeBytes",
            VfsOperation.WRITE,
        )
        path.value.length > maxPathLength -> VfsFailure(
            VfsErrorKind.INVALID_PATH,
            path,
            "path length ${path.value.length} exceeds limit $maxPathLength",
            VfsOperation.WRITE,
        )
        else -> null
    }

    public companion object {
        public val FULL: VfsCapabilities = VfsCapabilities(
            supportsXattrs = true,
            supportsLocking = true,
            supportsVersioning = true,
        )
        public val READ_ONLY: VfsCapabilities = VfsCapabilities(readOnly = true)
        public val MINIMAL: VfsCapabilities = VfsCapabilities(
            supportsWatch = false,
            supportsMove = false,
            supportsDirectories = false,
        )
    }
}

/**
 * Byte-size units, binary and decimal, for quota and accounting display.
 */
public enum class SizeUnit(public val suffix: String, public val bytesPerUnit: Long) {
    BYTE("B", 1L),
    KIBIBYTE("KiB", 1024L),
    MEBIBYTE("MiB", 1048576L),
    GIBIBYTE("GiB", 1073741824L),
    TEBIBYTE("TiB", 1099511627776L),
    KILOBYTE("kB", 1000L),
    MEGABYTE("MB", 1000000L),
    GIGABYTE("GB", 1000000000L),
    ;

    public fun toBytes(amount: Long): Long = amount * bytesPerUnit

    public fun fromBytes(bytes: Long): Double = bytes.toDouble() / bytesPerUnit.toDouble()

    public companion object {
        public fun fromSuffix(suffix: String): SizeUnit? =
            entries.firstOrNull { it.suffix.equals(suffix, ignoreCase = true) }
    }
}

/**
 * Formatting and parsing of byte sizes such as `12.5 MiB`, `300kB` or `42`.
 */
public object ByteSizes {
    public fun format(bytes: Long, binary: Boolean = true): String {
        require(bytes >= 0) { "bytes must be >= 0" }
        val units = if (binary) {
            listOf(SizeUnit.TEBIBYTE, SizeUnit.GIBIBYTE, SizeUnit.MEBIBYTE, SizeUnit.KIBIBYTE)
        } else {
            listOf(SizeUnit.GIGABYTE, SizeUnit.MEGABYTE, SizeUnit.KILOBYTE)
        }
        for (unit in units) {
            if (bytes >= unit.bytesPerUnit) {
                val value = unit.fromBytes(bytes)
                val text = if (value >= 100) {
                    value.toLong().toString()
                } else {
                    val rounded = (value * 10).toLong() / 10.0
                    rounded.toString()
                }
                return "$text ${unit.suffix}"
            }
        }
        return "$bytes B"
    }

    public fun parse(text: String): Long {
        val trimmed = text.trim()
        require(trimmed.isNotEmpty()) { "size text must not be blank" }
        val splitAt = trimmed.indexOfFirst { it.isLetter() }
        if (splitAt < 0) return trimmed.toLong()
        val amount = trimmed.substring(0, splitAt).trim().toDouble()
        val suffix = trimmed.substring(splitAt).trim()
        val unit = SizeUnit.fromSuffix(suffix)
            ?: throw IllegalArgumentException("unknown size unit: '$suffix'")
        return (amount * unit.bytesPerUnit).toLong()
    }

    public fun percentOf(part: Long, whole: Long): Double =
        if (whole <= 0) 0.0 else part.toDouble() * 100.0 / whole.toDouble()

    public fun formatPercent(part: Long, whole: Long): String {
        val percent = percentOf(part, whole)
        val rounded = (percent * 10).toLong() / 10.0
        return "$rounded%"
    }
}

/**
 * Sort orders for listings, queries and tree rendering.
 */
public enum class PathSortOrder(public val label: String) {
    PATH_ASC("path ascending"),
    PATH_DESC("path descending"),
    NAME_ASC("name ascending"),
    NAME_DESC("name descending"),
    SIZE_ASC("size ascending"),
    SIZE_DESC("size descending"),
    DEPTH_ASC("depth ascending"),
    DEPTH_DESC("depth descending"),
    EXTENSION("by extension then path"),
    NATURAL("natural numeric order"),
}

/**
 * Natural ordering: embedded numbers compare numerically, so `file2` sorts
 * before `file10`. Case-insensitive unless [caseSensitive] is set.
 */
public object NaturalOrder {
    public fun compare(left: String, right: String, caseSensitive: Boolean = false): Int {
        var i = 0
        var j = 0
        while (i < left.length && j < right.length) {
            val a = left[i]
            val b = right[j]
            if (a.isDigit() && b.isDigit()) {
                var endI = i
                while (endI < left.length && left[endI].isDigit()) endI++
                var endJ = j
                while (endJ < right.length && right[endJ].isDigit()) endJ++
                val numA = left.substring(i, endI).trimStart('0')
                val numB = right.substring(j, endJ).trimStart('0')
                if (numA.length != numB.length) return numA.length - numB.length
                val byDigits = numA.compareTo(numB)
                if (byDigits != 0) return byDigits
                i = endI
                j = endJ
            } else {
                val ca = if (caseSensitive) a else a.lowercaseChar()
                val cb = if (caseSensitive) b else b.lowercaseChar()
                if (ca != cb) return ca - cb
                i++
                j++
            }
        }
        return (left.length - i) - (right.length - j)
    }

    public val COMPARATOR: Comparator<String> = Comparator { a, b -> compare(a, b) }

    public fun sorted(values: List<String>): List<String> = values.sortedWith(COMPARATOR)
}
