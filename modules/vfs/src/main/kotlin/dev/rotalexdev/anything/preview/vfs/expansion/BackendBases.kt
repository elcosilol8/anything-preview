package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.InMemoryVfs
import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VfsEvent
import dev.rotalexdev.anything.preview.vfs.VfsException
import dev.rotalexdev.anything.preview.vfs.VfsListener
import dev.rotalexdev.anything.preview.vfs.VfsNodeKind
import dev.rotalexdev.anything.preview.vfs.VfsSnapshot
import dev.rotalexdev.anything.preview.vfs.VfsStat
import dev.rotalexdev.anything.preview.vfs.VfsSubscription
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/**
 * Backend building blocks for API 09 expansion.
 *
 * [DelegatingVfs] forwards everything to a delegate so a wrapper only
 * overrides what it changes. [PolicyVfs] adds before/after hooks around
 * every operation (quota, ACL, audit, metrics, rate limiting, locking).
 * [CodecVfs] transforms file bytes on the way in and out (compression,
 * Base64, text normalization, encryption). Structural backends that do not
 * fit either shape (union, mount table, mirror, versioned, trash,
 * transactional, journaling, content-addressed, symlink) live in their own
 * files and compose these bases where they can.
 */
public open class DelegatingVfs(protected val delegate: VirtualFileSystem) : VirtualFileSystem {
    override fun exists(path: VPath): Boolean = delegate.exists(path)

    override fun stat(path: VPath): VfsStat? = delegate.stat(path)

    override fun read(path: VPath): ByteArray? = delegate.read(path)

    override fun write(path: VPath, bytes: ByteArray) {
        delegate.write(path, bytes)
    }

    override fun mkdirs(path: VPath) {
        delegate.mkdirs(path)
    }

    override fun delete(path: VPath): Boolean = delegate.delete(path)

    override fun move(from: VPath, to: VPath) {
        delegate.move(from, to)
    }

    override fun list(path: VPath): List<VfsStat> = delegate.list(path)

    override fun walk(root: VPath): List<VfsStat> = delegate.walk(root)

    override val currentSeq: Long get() = delegate.currentSeq

    override fun eventsSince(sinceSeq: Long): List<VfsEvent> = delegate.eventsSince(sinceSeq)

    override fun watch(listener: VfsListener): VfsSubscription = delegate.watch(listener)

    override fun snapshot(root: VPath): VfsSnapshot = delegate.snapshot(root)

    /** The wrapped backend, for tooling that needs to unwrap. */
    public fun unwrap(): VirtualFileSystem = delegate

    /** Innermost non-delegating backend. */
    public fun rootBackend(): VirtualFileSystem {
        var cursor: VirtualFileSystem = this
        while (cursor is DelegatingVfs) {
            cursor = cursor.delegate
        }
        return cursor
    }

    /** Wrapper chain from outermost to innermost, by simple class name. */
    public fun chainNames(): List<String> {
        val names = ArrayList<String>()
        var cursor: VirtualFileSystem = this
        while (cursor is DelegatingVfs) {
            names.add(cursor::class.simpleName ?: "DelegatingVfs")
            cursor = cursor.delegate
        }
        names.add(cursor::class.simpleName ?: "backend")
        return names
    }

    public open fun capabilities(): VfsCapabilities = VfsCapabilities.FULL
}

/**
 * Wrapper with policy hooks. [beforeOperation] may throw [VfsException] to
 * veto; [afterOperation] always runs and learns whether the call succeeded.
 * [transformWrite] may rewrite bytes before they reach the delegate.
 */
public abstract class PolicyVfs(delegate: VirtualFileSystem) : DelegatingVfs(delegate) {
    protected open fun beforeOperation(operation: VfsOperation, path: VPath, sizeBytes: Long) {
    }

    protected open fun afterOperation(operation: VfsOperation, path: VPath, success: Boolean, bytesTransferred: Long) {
    }

    protected open fun transformWrite(path: VPath, bytes: ByteArray): ByteArray = bytes

    protected fun veto(kind: VfsErrorKind, path: VPath, message: String): Nothing =
        throw VfsException("$kind at $path: $message")

    override fun read(path: VPath): ByteArray? {
        beforeOperation(VfsOperation.READ, path, -1)
        return try {
            val bytes = delegate.read(path)
            afterOperation(VfsOperation.READ, path, true, bytes?.size?.toLong() ?: 0)
            bytes
        } catch (failure: Throwable) {
            afterOperation(VfsOperation.READ, path, false, 0)
            throw failure
        }
    }

    override fun write(path: VPath, bytes: ByteArray) {
        val transformed = transformWrite(path, bytes)
        beforeOperation(VfsOperation.WRITE, path, transformed.size.toLong())
        try {
            delegate.write(path, transformed)
            afterOperation(VfsOperation.WRITE, path, true, transformed.size.toLong())
        } catch (failure: Throwable) {
            afterOperation(VfsOperation.WRITE, path, false, 0)
            throw failure
        }
    }

    override fun mkdirs(path: VPath) {
        beforeOperation(VfsOperation.MKDIR, path, 0)
        try {
            delegate.mkdirs(path)
            afterOperation(VfsOperation.MKDIR, path, true, 0)
        } catch (failure: Throwable) {
            afterOperation(VfsOperation.MKDIR, path, false, 0)
            throw failure
        }
    }

    override fun delete(path: VPath): Boolean {
        beforeOperation(VfsOperation.DELETE, path, -1)
        return try {
            val deleted = delegate.delete(path)
            afterOperation(VfsOperation.DELETE, path, deleted, 0)
            deleted
        } catch (failure: Throwable) {
            afterOperation(VfsOperation.DELETE, path, false, 0)
            throw failure
        }
    }

    override fun move(from: VPath, to: VPath) {
        beforeOperation(VfsOperation.MOVE, from, -1)
        beforeOperation(VfsOperation.WRITE, to, -1)
        try {
            delegate.move(from, to)
            afterOperation(VfsOperation.MOVE, from, true, 0)
        } catch (failure: Throwable) {
            afterOperation(VfsOperation.MOVE, from, false, 0)
            throw failure
        }
    }

    override fun list(path: VPath): List<VfsStat> {
        beforeOperation(VfsOperation.LIST, path, -1)
        val result = delegate.list(path)
        afterOperation(VfsOperation.LIST, path, true, result.size.toLong())
        return result
    }

    override fun stat(path: VPath): VfsStat? {
        beforeOperation(VfsOperation.STAT, path, -1)
        val result = delegate.stat(path)
        afterOperation(VfsOperation.STAT, path, result != null, result?.sizeBytes ?: 0)
        return result
    }
}

/**
 * Wrapper that encodes file bytes before storage and decodes on read.
 * Directory structure, names and events pass through unchanged; sizes seen
 * through [stat] are the stored (encoded) sizes, which is what quota and
 * accounting over the delegate should measure.
 */
public abstract class CodecVfs(delegate: VirtualFileSystem) : DelegatingVfs(delegate) {
    protected abstract fun encode(path: VPath, bytes: ByteArray): ByteArray

    protected abstract fun decode(path: VPath, bytes: ByteArray): ByteArray

    override fun write(path: VPath, bytes: ByteArray) {
        delegate.write(path, encode(path, bytes))
    }

    override fun read(path: VPath): ByteArray? {
        val stored = delegate.read(path) ?: return null
        return decode(path, stored)
    }

    /** Stored size without decoding; null when missing. */
    public fun storedSize(path: VPath): Long? = delegate.stat(path)?.sizeBytes

    /** Decoded size; reads the file. Null when missing. */
    public fun decodedSize(path: VPath): Long? = read(path)?.size?.toLong()

    /** Ratio stored/decoded for [path]; below 1 means the codec shrank it. */
    public fun ratio(path: VPath): Double? {
        val stored = storedSize(path) ?: return null
        val decoded = decodedSize(path) ?: return null
        if (decoded == 0L) return 1.0
        return stored.toDouble() / decoded.toDouble()
    }
}

/** Read-only view: reads pass, every mutation is vetoed with a clear error. */
public class ReadOnlyVfs(delegate: VirtualFileSystem) : PolicyVfs(delegate) {
    override fun beforeOperation(operation: VfsOperation, path: VPath, sizeBytes: Long) {
        if (operation.mutating) {
            veto(VfsErrorKind.READ_ONLY, path, "read-only backend rejects ${operation.label}")
        }
    }

    override fun capabilities(): VfsCapabilities = VfsCapabilities.READ_ONLY
}

/**
 * Chroot view: [root] of the delegate becomes `/` here. Paths cannot escape
 * because every operation is re-rooted before it reaches the delegate.
 */
public class ChrootVfs(delegate: VirtualFileSystem, public val root: VPath) : DelegatingVfs(delegate) {
    init {
        delegate.mkdirs(root)
    }

    private fun map(path: VPath): VPath = if (path == VPath.ROOT) root else VPath.of(root.value + path.value)

    private fun unmap(path: VPath): VPath = PathAlgebra.stripPrefix(root, path) ?: VPath.ROOT

    private fun remapStat(stat: VfsStat): VfsStat =
        VfsStat(unmap(stat.path), stat.kind, stat.sizeBytes, stat.modifiedSeq)

    override fun exists(path: VPath): Boolean = delegate.exists(map(path))

    override fun stat(path: VPath): VfsStat? = delegate.stat(map(path))?.let { remapStat(it) }

    override fun read(path: VPath): ByteArray? = delegate.read(map(path))

    override fun write(path: VPath, bytes: ByteArray) {
        delegate.write(map(path), bytes)
    }

    override fun mkdirs(path: VPath) {
        delegate.mkdirs(map(path))
    }

    override fun delete(path: VPath): Boolean {
        require(path != VPath.ROOT) { "cannot delete chroot root" }
        return delegate.delete(map(path))
    }

    override fun move(from: VPath, to: VPath) {
        delegate.move(map(from), map(to))
    }

    override fun list(path: VPath): List<VfsStat> = delegate.list(map(path)).map { remapStat(it) }

    override fun walk(root: VPath): List<VfsStat> = delegate.walk(map(root)).map { remapStat(it) }

    override fun snapshot(root: VPath): VfsSnapshot {
        val inner = delegate.snapshot(map(root))
        return VfsSnapshot(inner.hashes.mapKeys { (path, _) -> unmap(path) })
    }

    override fun watch(listener: VfsListener): VfsSubscription = delegate.watch { event ->
        if (PathAlgebra.isSelfOrAncestor(root, event.path)) {
            listener.onEvent(remapEvent(event))
        }
    }

    private fun remapEvent(event: VfsEvent): VfsEvent = when (event) {
        is VfsEvent.Created -> VfsEvent.Created(event.seq, unmap(event.path), event.kind)
        is VfsEvent.Modified -> VfsEvent.Modified(event.seq, unmap(event.path), event.sizeBytes)
        is VfsEvent.Deleted -> VfsEvent.Deleted(event.seq, unmap(event.path), event.kind)
        is VfsEvent.Moved -> VfsEvent.Moved(event.seq, unmap(event.from), unmap(event.path))
    }
}

/** Configuration for [FilteredVfs]. */
public data class FilterConfig(
    public val allow: GlobSet = GlobSet.ALL,
    public val deny: GlobSet = GlobSet.NONE,
    public val hideDotFiles: Boolean = false,
    public val maxFileSizeBytes: Long = Long.MAX_VALUE,
    public val allowedExtensions: Set<String> = emptySet(),
    public val deniedExtensions: Set<String> = emptySet(),
    public val denyBackupFiles: Boolean = false,
    public val denyGeneratedDirs: Boolean = false,
) {
    public fun rejectionReason(path: VPath, sizeBytes: Long): String? {
        val extension = PathAlgebra.normalizedExtension(path)
        return when {
            path == VPath.ROOT -> null
            !allow.matches(path) -> "path does not match allow patterns"
            deny.patternCount > 0 && deny.matches(path) ->
                "path matches deny patterns"
            hideDotFiles && PathAlgebra.hasHiddenSegment(path) ->
                "dot-files are hidden"
            sizeBytes > maxFileSizeBytes ->
                "file of $sizeBytes bytes exceeds limit $maxFileSizeBytes"
            allowedExtensions.isNotEmpty() &&
                extension !in allowedExtensions ->
                "extension '.$extension' is not allowed"
            extension in deniedExtensions ->
                "extension '.$extension' is denied"
            denyBackupFiles && PathAlgebra.isBackupName(path) ->
                "backup files are denied"
            denyGeneratedDirs && PathAlgebra.isInGeneratedDir(path) ->
                "generated directories are denied"
            else -> null
        }
    }
}

/**
 * Filtered view: writes outside the filter are vetoed and listings hide
 * filtered paths, so a preview can expose only sources of a larger tree.
 */
public class FilteredVfs(delegate: VirtualFileSystem, public val config: FilterConfig = FilterConfig()) :
    PolicyVfs(delegate) {
    private var rejectedWrites: Long = 0

    public val rejectedWriteCount: Long get() = synchronized(this) { rejectedWrites }

    override fun beforeOperation(operation: VfsOperation, path: VPath, sizeBytes: Long) {
        if (operation == VfsOperation.WRITE || operation == VfsOperation.MKDIR) {
            val reason = config.rejectionReason(path, maxOf(sizeBytes, 0))
            if (reason != null) {
                synchronized(this) { rejectedWrites++ }
                veto(VfsErrorKind.PERMISSION_DENIED, path, reason)
            }
        }
    }

    override fun list(path: VPath): List<VfsStat> =
        super.list(path).filter { config.rejectionReason(it.path, 0) == null }

    override fun walk(root: VPath): List<VfsStat> =
        delegate.walk(root).filter { config.rejectionReason(it.path, 0) == null }

    public fun isVisible(path: VPath): Boolean = config.rejectionReason(path, 0) == null

    public fun explain(path: VPath): String = config.rejectionReason(path, 0) ?: "visible"
}

/** Fresh in-memory backend pre-seeded from [files]; handy for tests and templates. */
public fun seededVfs(files: Map<String, String>): InMemoryVfs {
    val vfs = InMemoryVfs()
    for ((path, text) in files) {
        vfs.writeText(VPath.of(path), text)
    }
    return vfs
}

/** Copies every file under [root] from [source] into [target], preserving paths. */
public fun copyTree(source: VirtualFileSystem, target: VirtualFileSystem, root: VPath = VPath.ROOT): Int {
    var copied = 0
    for (stat in source.walk(root)) {
        val bytes = source.read(stat.path) ?: continue
        target.write(stat.path, bytes)
        copied++
    }
    return copied
}

/** Total bytes of all files under [root]. */
public fun VirtualFileSystem.totalBytes(root: VPath = VPath.ROOT): Long = walk(root).sumOf { it.sizeBytes }

/** Number of files under [root]. */
public fun VirtualFileSystem.fileCount(root: VPath = VPath.ROOT): Int = walk(root).size

/** True when [path] exists and is a directory. */
public fun VirtualFileSystem.isDirectory(path: VPath): Boolean = stat(path)?.kind == VfsNodeKind.DIRECTORY

/** True when [path] exists and is a file. */
public fun VirtualFileSystem.isFile(path: VPath): Boolean = stat(path)?.kind == VfsNodeKind.FILE
