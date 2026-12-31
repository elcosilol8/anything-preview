package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/*
 * Content-defined chunking and delta encoding.
 *
 * Files are split at boundaries chosen by a rolling hash, so inserting
 * bytes early in a file only disturbs nearby chunks — the property that
 * makes delta sync and deduplication effective. A [FileDelta] describes a
 * new version as a sequence of "copy chunk" and "literal bytes" ops
 * against the chunk set of the old version.
 */

/** Chunking parameters: target average size and hard bounds. */
public data class ChunkingConfig(
    public val minChunkBytes: Int = 512,
    public val targetChunkBytes: Int = 4096,
    public val maxChunkBytes: Int = 16384,
) {
    init {
        require(minChunkBytes >= 16) { "minChunkBytes must be >= 16" }
        require(targetChunkBytes >= minChunkBytes) {
            "targetChunkBytes must be >= minChunkBytes"
        }
        require(maxChunkBytes >= targetChunkBytes) {
            "maxChunkBytes must be >= targetChunkBytes"
        }
    }

    /** Boundary when the low [maskBits] of the rolling hash are all set. */
    public val maskBits: Int
        get() {
            var bits = 0
            var value = targetChunkBytes
            while (value > 1) {
                value = value shr 1
                bits++
            }
            return bits
        }
}

/** One content-defined chunk. */
public data class Chunk(public val offset: Int, public val length: Int, public val hashHex: String) {
    public val endOffset: Int get() = offset + length
}

public object Chunker {
    private const val WINDOW: Int = 48
    private const val BASE: Long = 257

    /** Splits [bytes] into content-defined chunks. */
    public fun chunk(bytes: ByteArray, config: ChunkingConfig = ChunkingConfig()): List<Chunk> {
        if (bytes.isEmpty()) return emptyList()
        val mask = (1L shl config.maskBits) - 1
        val chunks = ArrayList<Chunk>()
        var chunkStart = 0
        var rolling = 0L
        var index = 0
        while (index < bytes.size) {
            val incoming = bytes[index].toLong() and 0xFF
            rolling = rolling * BASE + incoming
            if (index >= WINDOW) {
                val outgoing = bytes[index - WINDOW].toLong() and 0xFF
                rolling -= outgoing * powBase(WINDOW)
            }
            val chunkLength = index - chunkStart + 1
            val boundary = chunkLength >= config.maxChunkBytes ||
                (chunkLength >= config.minChunkBytes && (rolling and mask) == mask)
            if (boundary && index + 1 < bytes.size) {
                chunks.add(makeChunk(bytes, chunkStart, chunkLength))
                chunkStart = index + 1
                rolling = 0
            }
            index++
        }
        if (chunkStart < bytes.size) {
            chunks.add(makeChunk(bytes, chunkStart, bytes.size - chunkStart))
        }
        return chunks
    }

    private fun makeChunk(bytes: ByteArray, offset: Int, length: Int): Chunk = Chunk(
        offset = offset,
        length = length,
        hashHex = Hashes.sha256Hex(bytes.copyOfRange(offset, offset + length)),
    )

    private fun powBase(exponent: Int): Long {
        var result = 1L
        repeat(exponent) { result *= BASE }
        return result
    }

    /** Chunk hashes of a file in a VFS, or empty when missing. */
    public fun chunkFile(vfs: VirtualFileSystem, path: VPath, config: ChunkingConfig = ChunkingConfig()): List<Chunk> {
        val bytes = vfs.read(path) ?: return emptyList()
        return chunk(bytes, config)
    }
}

public sealed interface DeltaOp {
    /** Copy the chunk with this hash from the old version. */
    public data class CopyChunk(public val hashHex: String, public val length: Int) : DeltaOp

    /** Literal new bytes (Base64 in encoded form). */
    public data class Literal(public val bytes: ByteArray) : DeltaOp {
        override fun equals(other: Any?): Boolean = other is Literal && bytes.contentEquals(other.bytes)

        override fun hashCode(): Int = bytes.contentHashCode()
    }
}

/** Delta from one file version to another. */
public data class FileDelta(
    public val ops: List<DeltaOp>,
    public val oldSize: Int,
    public val newSize: Int,
    public val newHashHex: String,
) {
    public val literalBytes: Int
        get() = ops.filterIsInstance<DeltaOp.Literal>().sumOf { it.bytes.size }

    public val copiedBytes: Int
        get() = ops.filterIsInstance<DeltaOp.CopyChunk>().sumOf { it.length }

    /** Fraction of the new file that must be transferred as literals. */
    public val transferRatio: Double
        get() = if (newSize == 0) 0.0 else literalBytes.toDouble() / newSize.toDouble()

    public fun describe(): String = "delta $oldSize -> $newSize bytes: ${ops.size} ops, " +
        "$literalBytes literal, $copiedBytes copied"

    /** Text encoding, one op per line: `C hash length` or `L base64`. */
    public fun encode(): String = buildString {
        append("delta1 ").append(oldSize).append(' ').append(newSize)
        append(' ').append(newHashHex)
        for (op in ops) {
            append('\n')
            when (op) {
                is DeltaOp.CopyChunk ->
                    append("C ").append(op.hashHex).append(' ').append(op.length)
                is DeltaOp.Literal ->
                    append("L ").append(Hashes.toBase64(op.bytes))
            }
        }
    }

    public companion object {
        public fun decode(encoded: String): FileDelta {
            val lines = encoded.lines().filter { it.isNotBlank() }
            require(lines.isNotEmpty()) { "empty delta" }
            val header = lines.first().split(' ')
            require(header.size == 4 && header[0] == "delta1") { "bad delta header" }
            val ops = lines.drop(1).map { line ->
                when {
                    line.startsWith("C ") -> {
                        val parts = line.split(' ')
                        DeltaOp.CopyChunk(parts[1], parts[2].toInt())
                    }
                    line.startsWith("L ") -> DeltaOp.Literal(Hashes.fromBase64(line.drop(2)))
                    else -> throw IllegalArgumentException("bad delta op: $line")
                }
            }
            return FileDelta(ops, header[1].toInt(), header[2].toInt(), header[3])
        }
    }
}

public object DeltaSync {
    /** Computes the delta from [oldBytes] to [newBytes]. */
    public fun compute(
        oldBytes: ByteArray,
        newBytes: ByteArray,
        config: ChunkingConfig = ChunkingConfig(),
    ): FileDelta {
        val oldChunks = Chunker.chunk(oldBytes, config)
        val oldByHash = oldChunks.associateBy { it.hashHex }
        val newChunks = Chunker.chunk(newBytes, config)
        val ops = ArrayList<DeltaOp>()
        val literalBuffer = ArrayList<Byte>()
        fun flushLiterals() {
            if (literalBuffer.isNotEmpty()) {
                ops.add(DeltaOp.Literal(literalBuffer.toByteArray()))
                literalBuffer.clear()
            }
        }
        for (chunk in newChunks) {
            val match = oldByHash[chunk.hashHex]
            if (match != null && match.length == chunk.length) {
                flushLiterals()
                ops.add(DeltaOp.CopyChunk(chunk.hashHex, chunk.length))
            } else {
                for (index in chunk.offset until chunk.endOffset) {
                    literalBuffer.add(newBytes[index])
                }
            }
        }
        flushLiterals()
        return FileDelta(
            ops = ops,
            oldSize = oldBytes.size,
            newSize = newBytes.size,
            newHashHex = Hashes.sha256Hex(newBytes),
        )
    }

    /** Applies [delta] to [oldBytes], verifying the result hash. */
    public fun apply(oldBytes: ByteArray, delta: FileDelta, config: ChunkingConfig = ChunkingConfig()): ByteArray {
        require(oldBytes.size == delta.oldSize) {
            "delta base size mismatch: ${oldBytes.size} vs ${delta.oldSize}"
        }
        val oldChunks = Chunker.chunk(oldBytes, config).associateBy { it.hashHex }
        val out = ArrayList<Byte>(delta.newSize)
        for (op in delta.ops) {
            when (op) {
                is DeltaOp.CopyChunk -> {
                    val chunk = oldChunks[op.hashHex]
                        ?: throw IllegalArgumentException("missing chunk ${op.hashHex}")
                    for (index in chunk.offset until chunk.endOffset) {
                        out.add(oldBytes[index])
                    }
                }
                is DeltaOp.Literal -> op.bytes.forEach { out.add(it) }
            }
        }
        val result = out.toByteArray()
        require(Hashes.sha256Hex(result) == delta.newHashHex) {
            "delta result hash mismatch"
        }
        return result
    }

    /** Chunks of [newBytes] not present in [oldBytes]: the upload set. */
    public fun missingChunks(
        oldBytes: ByteArray,
        newBytes: ByteArray,
        config: ChunkingConfig = ChunkingConfig(),
    ): List<Chunk> {
        val oldHashes = Chunker.chunk(oldBytes, config).map { it.hashHex }.toSet()
        return Chunker.chunk(newBytes, config).filter { it.hashHex !in oldHashes }
    }

    private fun List<Byte>.toByteArray(): ByteArray {
        val result = ByteArray(size)
        forEachIndexed { index, byte -> result[index] = byte }
        return result
    }
}
