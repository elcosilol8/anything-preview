package dev.rotalexdev.anything.preview.vfs.expansion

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
 * Backend wrapper that tracks POSIX-style metadata (owner, group, mode,
 * xattrs) in a [MetadataStore] and enforces it for a [principal]:
 * reads need the read bit, writes the write bit, listing a directory
 * needs read+execute on it. System principal bypasses checks.
 * chmod/chown/xattr operations are exposed directly.
 */
public class MetadataVfs(
    private val delegate: VirtualFileSystem,
    public val principal: Principal,
    private val clock: LogicalClock = LogicalClock(),
) : VirtualFileSystem {
    public val store: MetadataStore = MetadataStore()

    private fun metadataFor(path: VPath): NodeMetadata {
        store.get(path)?.let { return it }
        val stat = delegate.stat(path)
        val created = if (stat?.kind == VfsNodeKind.DIRECTORY) {
            NodeMetadata.directory(path, clock.now())
        } else {
            NodeMetadata.file(path, stat?.sizeBytes ?: 0, clock.now())
        }.copy(owner = principal.id)
        store.put(created)
        return created
    }

    private fun require(path: VPath, operation: VfsOperation) {
        if (principal.isSystem) return
        if (!delegate.exists(path)) return
        val metadata = metadataFor(path)
        if (!metadata.can(principal, operation)) {
            throw VfsException(
                "PERMISSION_DENIED at $path: $operation not allowed " +
                    "for ${principal.id} (mode ${metadata.octalMode()}, " +
                    "owner ${metadata.owner})",
            )
        }
    }

    override fun exists(path: VPath): Boolean = delegate.exists(path)

    override fun stat(path: VPath): VfsStat? = delegate.stat(path)

    override fun read(path: VPath): ByteArray? {
        require(path, VfsOperation.READ)
        return delegate.read(path)
    }

    override fun write(path: VPath, bytes: ByteArray) {
        if (delegate.exists(path)) {
            require(path, VfsOperation.WRITE)
        } else {
            path.parent?.let { require(it, VfsOperation.WRITE) }
        }
        delegate.write(path, bytes)
        val existing = store.get(path)
        store.put(
            (
                existing ?: NodeMetadata.file(path, bytes.size.toLong(), clock.tick())
                    .copy(owner = principal.id)
                )
                .copy(
                    sizeBytes = bytes.size.toLong(),
                    modifiedTick = clock.tick(),
                ),
        )
    }

    override fun mkdirs(path: VPath) {
        delegate.mkdirs(path)
        if (store.get(path) == null) {
            store.put(
                NodeMetadata.directory(path, clock.tick())
                    .copy(owner = principal.id),
            )
        }
    }

    override fun delete(path: VPath): Boolean {
        path.parent?.let { require(it, VfsOperation.WRITE) }
        val deleted = delegate.delete(path)
        if (deleted) store.removeSubtree(path)
        return deleted
    }

    override fun move(from: VPath, to: VPath) {
        require(from, VfsOperation.MOVE)
        delegate.move(from, to)
        store.move(from, to)
    }

    override fun list(path: VPath): List<VfsStat> {
        require(path, VfsOperation.LIST)
        return delegate.list(path)
    }

    override fun walk(root: VPath): List<VfsStat> = delegate.walk(root)

    override val currentSeq: Long get() = delegate.currentSeq

    override fun eventsSince(sinceSeq: Long): List<VfsEvent> = delegate.eventsSince(sinceSeq)

    override fun watch(listener: VfsListener): VfsSubscription = delegate.watch(listener)

    override fun snapshot(root: VPath): VfsSnapshot = delegate.snapshot(root)

    /** Changes mode (octal like "644"); owner or system only. */
    public fun chmod(path: VPath, octalMode: String) {
        val metadata = metadataFor(path)
        requireOwner(metadata, "chmod")
        store.put(metadata.withMode(octalMode))
    }

    /** Changes owner/group; system only, like POSIX chown. */
    public fun chown(path: VPath, owner: String, group: String? = null) {
        if (!principal.isSystem) {
            throw VfsException("PERMISSION_DENIED at $path: chown needs system")
        }
        val metadata = metadataFor(path)
        store.put(
            metadata.copy(
                owner = owner,
                group = group ?: metadata.group,
            ),
        )
    }

    public fun metadata(path: VPath): NodeMetadata = metadataFor(path)

    public fun setXattr(path: VPath, name: String, value: String) {
        require(path, VfsOperation.WRITE)
        store.setXattr(path, name, value)
    }

    public fun getXattr(path: VPath, name: String): String? = store.getXattr(path, name)

    public fun xattrs(path: VPath): Map<String, String> = store.xattrsOf(path)

    /** Recursive chmod for files and directories separately. */
    public fun chmodRecursive(root: VPath, fileMode: String, directoryMode: String): Int {
        var changed = 0
        chmod(root, directoryMode)
        changed++
        for (stat in delegate.walk(root)) {
            chmod(stat.path, fileMode)
            changed++
        }
        return changed
    }

    /** `ls -l` style listing with mode, owner, group and size. */
    public fun longListing(path: VPath): String = buildString {
        for (stat in list(path)) {
            val metadata = metadataFor(stat.path)
            append(if (stat.kind == VfsNodeKind.DIRECTORY) 'd' else '-')
            append(metadata.symbolicMode()).append(' ')
            append(metadata.owner).append(' ')
            append(metadata.group).append(' ')
            append(stat.sizeBytes.toString().padStart(8)).append(' ')
            append(stat.path.name).append('\n')
        }
    }

    private fun requireOwner(metadata: NodeMetadata, operation: String) {
        if (!principal.isSystem && principal.id != metadata.owner) {
            throw VfsException(
                "PERMISSION_DENIED at ${metadata.path}: $operation " +
                    "needs owner ${metadata.owner}",
            )
        }
    }
}

/** Hex dump and binary diff utilities for inspecting file content. */
public object HexDiff {
    public fun dump(bytes: ByteArray, bytesPerLine: Int = 16): String {
        require(bytesPerLine > 0) { "bytesPerLine must be positive" }
        return buildString {
            var offset = 0
            while (offset < bytes.size) {
                val end = minOf(offset + bytesPerLine, bytes.size)
                append("%08x  ".format(offset))
                for (index in offset until offset + bytesPerLine) {
                    if (index < end) {
                        append("%02x ".format(bytes[index]))
                    } else {
                        append("   ")
                    }
                    if (index - offset == bytesPerLine / 2 - 1) append(' ')
                }
                append(" |")
                for (index in offset until end) {
                    val byte = bytes[index].toInt() and 0xFF
                    append(
                        if (byte in 32..126) byte.toChar() else '.',
                    )
                }
                append("|\n")
                offset = end
            }
            append("%08x\n".format(bytes.size))
        }
    }

    public data class ByteRange(public val start: Int, public val oldLength: Int, public val newLength: Int)

    /**
     * Differing ranges between two byte arrays using common prefix/suffix
     * trimming plus per-byte comparison of the middle. Exact for the
     * common cases (append, truncate, in-place edits); a moved block
     * shows as one large range (declared limitation).
     */
    public fun diffRanges(oldBytes: ByteArray, newBytes: ByteArray): List<ByteRange> {
        var prefix = 0
        val minSize = minOf(oldBytes.size, newBytes.size)
        while (prefix < minSize && oldBytes[prefix] == newBytes[prefix]) {
            prefix++
        }
        var suffix = 0
        while (suffix < minSize - prefix &&
            oldBytes[oldBytes.size - 1 - suffix] ==
            newBytes[newBytes.size - 1 - suffix]
        ) {
            suffix++
        }
        val oldMiddle = oldBytes.size - prefix - suffix
        val newMiddle = newBytes.size - prefix - suffix
        if (oldMiddle == 0 && newMiddle == 0) return emptyList()
        if (oldMiddle == newMiddle) {
            val ranges = ArrayList<ByteRange>()
            var index = 0
            while (index < oldMiddle) {
                if (oldBytes[prefix + index] == newBytes[prefix + index]) {
                    index++
                    continue
                }
                val start = index
                while (index < oldMiddle &&
                    oldBytes[prefix + index] != newBytes[prefix + index]
                ) {
                    index++
                }
                ranges += ByteRange(prefix + start, index - start, index - start)
            }
            return ranges
        }
        return listOf(ByteRange(prefix, oldMiddle, newMiddle))
    }

    public fun describeDiff(oldBytes: ByteArray, newBytes: ByteArray): String {
        val ranges = diffRanges(oldBytes, newBytes)
        if (ranges.isEmpty()) return "identical (${oldBytes.size} B)"
        return buildString {
            append(oldBytes.size).append(" -> ").append(newBytes.size)
            append(" B, ").append(ranges.size).append(" ranges")
            for (range in ranges) {
                append("\n  @").append(range.start)
                append(" old ").append(range.oldLength)
                append(" B, new ").append(range.newLength).append(" B")
            }
        }
    }

    /** First offset where the arrays differ, or -1 when equal prefix. */
    public fun firstDifference(oldBytes: ByteArray, newBytes: ByteArray): Int {
        val minSize = minOf(oldBytes.size, newBytes.size)
        for (index in 0 until minSize) {
            if (oldBytes[index] != newBytes[index]) return index
        }
        return if (oldBytes.size == newBytes.size) -1 else minSize
    }
}
