package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/*
 * Archive export/import and incremental backup.
 *
 * The native format (`RVA1`) is a simple length-prefixed container with a
 * per-file SHA-256 and a Merkle root in the header, so a corrupted archive
 * is detected before anything is imported. ZIP export/import is provided
 * for interchange. [BackupManager] chains incremental backups: each backup
 * stores only files changed since the previous one, and restore replays
 * the chain.
 */

/** One file inside an archive. */
public data class ArchiveEntry(
    public val path: VPath,
    public val sizeBytes: Long,
    public val hashHex: String,
    public val tick: Long,
)

/** Archive header summary. */
public data class ArchiveInfo(
    public val format: String,
    public val entries: List<ArchiveEntry>,
    public val merkleRootHex: String,
    public val createdTick: Long,
) {
    public val fileCount: Int get() = entries.size

    public val totalBytes: Long get() = entries.sumOf { it.sizeBytes }

    public fun describe(): String = "$format archive: $fileCount files, ${ByteSizes.format(totalBytes)}, " +
        "root ${merkleRootHex.take(12)}, t=$createdTick"
}

public object VfsArchive {
    private const val MAGIC: String = "RVA1"

    /** Exports [root] of [vfs] to the native archive format. */
    public fun export(
        vfs: VirtualFileSystem,
        root: VPath = VPath.ROOT,
        clock: LogicalClock = LogicalClock(),
        ignore: IgnoreRules = IgnoreRules.EMPTY,
    ): ByteArray {
        val files = vfs.walk(root).filter { !ignore.isIgnored(it.path) }
        val contents = files.associate { it.path to (vfs.read(it.path) ?: ByteArray(0)) }
        val merkle = MerkleTree.ofFiles(contents)
        val out = ByteArrayOutputStream()
        out.write(MAGIC.encodeToByteArray())
        out.writeLong(clock.tick())
        out.writeString(merkle.rootHex)
        out.writeInt(files.size)
        for (stat in files) {
            val bytes = contents[stat.path] ?: ByteArray(0)
            out.writeString(stat.path.value)
            out.writeLong(stat.modifiedSeq)
            out.writeString(Hashes.sha256Hex(bytes))
            out.writeInt(bytes.size)
            out.write(bytes)
        }
        return out.toByteArray()
    }

    /** Reads only the header/entry table of a native archive. */
    public fun inspect(archive: ByteArray): ArchiveInfo {
        val reader = ArchiveReader(archive)
        val magic = reader.readStringRaw(4)
        require(magic == MAGIC) { "not an RVA1 archive (magic=$magic)" }
        val createdTick = reader.readLong()
        val merkleRoot = reader.readString()
        val count = reader.readInt()
        val entries = ArrayList<ArchiveEntry>()
        repeat(count) {
            val path = VPath.of(reader.readString())
            val tick = reader.readLong()
            val hash = reader.readString()
            val size = reader.readInt()
            reader.skip(size)
            entries.add(ArchiveEntry(path, size.toLong(), hash, tick))
        }
        return ArchiveInfo(MAGIC, entries, merkleRoot, createdTick)
    }

    /**
     * Imports a native archive into [target] under [root]. Every file hash
     * and the Merkle root are verified first; a corrupt archive imports
     * nothing. Returns files written.
     */
    public fun import(archive: ByteArray, target: VirtualFileSystem, root: VPath = VPath.ROOT): Int {
        val reader = ArchiveReader(archive)
        require(reader.readStringRaw(4) == MAGIC) { "not an RVA1 archive" }
        reader.readLong()
        val expectedRoot = reader.readString()
        val count = reader.readInt()
        val files = LinkedHashMap<VPath, ByteArray>()
        repeat(count) {
            val path = VPath.of(reader.readString())
            reader.readLong()
            val hash = reader.readString()
            val size = reader.readInt()
            val bytes = reader.readBytes(size)
            require(Hashes.sha256Hex(bytes) == hash) { "archive corrupt at $path" }
            files[path] = bytes
        }
        val actualRoot = MerkleTree.ofFiles(files).rootHex
        require(actualRoot == expectedRoot) { "archive Merkle root mismatch" }
        for ((path, bytes) in files) {
            val destination = if (root == VPath.ROOT) {
                path
            } else {
                PathAlgebra.join(root, path.segments)
            }
            target.write(destination, bytes)
        }
        return files.size
    }

    /** Exports [root] as a ZIP archive for interchange. */
    public fun exportZip(
        vfs: VirtualFileSystem,
        root: VPath = VPath.ROOT,
        ignore: IgnoreRules = IgnoreRules.EMPTY,
    ): ByteArray {
        val buffer = ByteArrayOutputStream()
        ZipOutputStream(buffer).use { zip ->
            for (stat in vfs.walk(root)) {
                if (ignore.isIgnored(stat.path)) continue
                val entry = ZipEntry(stat.path.value.trimStart('/'))
                entry.time = 0
                zip.putNextEntry(entry)
                zip.write(vfs.read(stat.path) ?: ByteArray(0))
                zip.closeEntry()
            }
        }
        return buffer.toByteArray()
    }

    /** Imports a ZIP archive; directory entries are created, files written. */
    public fun importZip(archive: ByteArray, target: VirtualFileSystem, root: VPath = VPath.ROOT): Int {
        var written = 0
        ZipInputStream(ByteArrayInputStream(archive)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val relative = entry.name.trim('/')
                if (relative.isNotEmpty()) {
                    val destination = PathAlgebra.join(root, relative.split('/'))
                    if (entry.isDirectory) {
                        target.mkdirs(destination)
                    } else {
                        target.write(destination, zip.readBytes())
                        written++
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return written
    }

    /** Lists ZIP entry names without importing. */
    public fun zipEntries(archive: ByteArray): List<String> {
        val names = ArrayList<String>()
        ZipInputStream(ByteArrayInputStream(archive)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                names.add(entry.name)
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return names
    }

    private fun ByteArrayOutputStream.writeInt(value: Int) {
        write(Hashes.intBytes(value))
    }

    private fun ByteArrayOutputStream.writeLong(value: Long) {
        write(Hashes.longBytes(value))
    }

    private fun ByteArrayOutputStream.writeString(value: String) {
        val bytes = value.encodeToByteArray()
        writeInt(bytes.size)
        write(bytes)
    }

    private class ArchiveReader(private val bytes: ByteArray) {
        private var offset: Int = 0

        fun readStringRaw(length: Int): String {
            val text = bytes.copyOfRange(offset, offset + length).decodeToString()
            offset += length
            return text
        }

        fun readInt(): Int {
            val value = ((bytes[offset].toInt() and 0xFF) shl 24) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
                (bytes[offset + 3].toInt() and 0xFF)
            offset += 4
            return value
        }

        fun readLong(): Long {
            var value = 0L
            repeat(8) {
                value = (value shl 8) or (bytes[offset].toLong() and 0xFF)
                offset++
            }
            return value
        }

        fun readString(): String {
            val length = readInt()
            val text = bytes.copyOfRange(offset, offset + length).decodeToString()
            offset += length
            return text
        }

        fun readBytes(length: Int): ByteArray {
            val result = bytes.copyOfRange(offset, offset + length)
            offset += length
            return result
        }

        fun skip(length: Int) {
            offset += length
        }
    }
}

/** One incremental backup in a chain. */
public data class BackupRecord(
    public val id: Long,
    public val tick: Long,
    public val changedPaths: List<VPath>,
    public val deletedPaths: List<VPath>,
    public val archiveBytes: Int,
    public val merkleRootHex: String,
) {
    public fun describe(): String = "backup #$id t=$tick: ${changedPaths.size} changed, " +
        "${deletedPaths.size} deleted, ${ByteSizes.format(archiveBytes.toLong())}"
}

/**
 * Incremental backup chain over a source tree. The first backup is full;
 * later backups archive only changed files plus the deletion list.
 * [restore] replays the chain up to a chosen backup into a target.
 */
public class BackupManager(
    private val source: VirtualFileSystem,
    private val clock: LogicalClock = LogicalClock(),
    private val root: VPath = VPath.ROOT,
) {
    private class StoredBackup(val record: BackupRecord, val archive: ByteArray, val hashes: Map<VPath, String>)

    private val backups = ArrayList<StoredBackup>()
    private var nextId: Long = 1

    public fun backups(): List<BackupRecord> = backups.map { it.record }

    public val backupCount: Int get() = backups.size

    public fun createBackup(): BackupRecord {
        val currentHashes = source.walk(root).associate { stat ->
            stat.path to Hashes.sha256Hex(source.read(stat.path) ?: ByteArray(0))
        }
        val previousHashes = backups.lastOrNull()?.hashes ?: emptyMap()
        val changed = currentHashes.entries
            .filter { (path, hash) -> previousHashes[path] != hash }
            .map { it.key }
            .sortedBy { it.value }
        val deleted = (previousHashes.keys - currentHashes.keys)
            .sortedBy { it.value }
        val staging = dev.rotalexdev.anything.preview.vfs.InMemoryVfs()
        for (path in changed) {
            source.read(path)?.let { staging.write(path, it) }
        }
        val archive = VfsArchive.export(staging, clock = clock)
        val record = BackupRecord(
            id = nextId++,
            tick = clock.tick(),
            changedPaths = changed,
            deletedPaths = deleted,
            archiveBytes = archive.size,
            merkleRootHex = MerkleTree.ofFiles(
                currentHashes.keys.associateWith {
                    source.read(it) ?: ByteArray(0)
                },
            ).rootHex,
        )
        backups.add(StoredBackup(record, archive, currentHashes))
        return record
    }

    /** Restores state as of backup [id] into [target]. Returns files written. */
    public fun restore(id: Long, target: VirtualFileSystem): Int {
        val upto = backups.takeWhile { it.record.id <= id }
        require(upto.isNotEmpty() && upto.last().record.id == id) {
            "unknown backup id: $id"
        }
        var written = 0
        for (backup in upto) {
            written += VfsArchive.import(backup.archive, target)
            for (deleted in backup.record.deletedPaths) {
                target.delete(deleted)
            }
        }
        return written
    }

    /** Restores the latest backup into [target]. */
    public fun restoreLatest(target: VirtualFileSystem): Int {
        val latest = backups.lastOrNull() ?: return 0
        return restore(latest.record.id, target)
    }

    /** Total bytes held by the chain. */
    public fun totalArchiveBytes(): Long = backups.sumOf { it.archive.size.toLong() }

    /** Drops backups older than the newest [keep] ones. */
    public fun prune(keep: Int): Int {
        require(keep >= 1) { "keep must be >= 1" }
        var dropped = 0
        while (backups.size > keep) {
            backups.removeAt(0)
            dropped++
        }
        return dropped
    }
}

/** Text manifest of a tree: `hash  size  path` lines, sha256sum-style. */
public object TreeManifest {
    public fun render(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): String =
        vfs.walk(root).joinToString("\n") { stat ->
            val bytes = vfs.read(stat.path) ?: ByteArray(0)
            "${Hashes.sha256Hex(bytes)}  ${bytes.size}  ${stat.path.value}"
        }

    public fun parse(manifest: String): Map<VPath, Pair<String, Long>> =
        manifest.lines().filter { it.isNotBlank() }.associate { line ->
            val parts = line.split(Regex("\\s+"), limit = 3)
            require(parts.size == 3) { "bad manifest line: $line" }
            VPath.of(parts[2]) to (parts[0] to parts[1].toLong())
        }

    /** Paths whose current content differs from the manifest, plus extras. */
    public fun verify(vfs: VirtualFileSystem, manifest: String, root: VPath = VPath.ROOT): List<VPath> {
        val expected = parse(manifest)
        val problems = ArrayList<VPath>()
        for ((path, hashAndSize) in expected) {
            val bytes = vfs.read(path)
            if (bytes == null || Hashes.sha256Hex(bytes) != hashAndSize.first) {
                problems.add(path)
            }
        }
        for (stat in vfs.walk(root)) {
            if (stat.path !in expected) problems.add(stat.path)
        }
        return problems.distinct().sortedBy { it.value }
    }
}
