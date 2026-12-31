package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import java.security.MessageDigest
import java.util.Base64

/**
 * Hashing for content identity: fast non-cryptographic hashes implemented
 * from their published recurrences (FNV, DJB2, SDBM, CRC-32, Adler-32,
 * Jenkins one-at-a-time, Murmur3 x86-32, xxHash32), cryptographic digests
 * via [MessageDigest], hex/Base64 codecs, Merkle trees over file sets and
 * hash chains for journals. Identity here is for change detection and
 * deduplication, never for password storage.
 */
public enum class HashAlgorithm(
    public val label: String,
    public val outputBits: Int,
    public val cryptographic: Boolean,
) {
    FNV1_32("FNV-1 32", 32, false),
    FNV1A_32("FNV-1a 32", 32, false),
    FNV1_64("FNV-1 64", 64, false),
    FNV1A_64("FNV-1a 64", 64, false),
    DJB2("DJB2", 64, false),
    SDBM("SDBM", 64, false),
    CRC32("CRC-32", 32, false),
    ADLER32("Adler-32", 32, false),
    JENKINS("Jenkins one-at-a-time", 32, false),
    MURMUR3_32("Murmur3 x86-32", 32, false),
    XXH32("xxHash32", 32, false),
    MD5("MD5", 128, true),
    SHA1("SHA-1", 160, true),
    SHA256("SHA-256", 256, true),
    SHA512("SHA-512", 512, true),
    ;

    public val hexLength: Int get() = outputBits / 4
}

// One function per hash algorithm by design.
@Suppress("TooManyFunctions")
public object Hashes {
    public fun hash(algorithm: HashAlgorithm, bytes: ByteArray, seed: Int = 0): ByteArray = when (algorithm) {
        HashAlgorithm.FNV1_32 -> intBytes(fnv1Hash32(bytes))
        HashAlgorithm.FNV1A_32 -> intBytes(fnv1a32(bytes))
        HashAlgorithm.FNV1_64 -> longBytes(fnv1Hash64(bytes))
        HashAlgorithm.FNV1A_64 -> longBytes(fnv1a64(bytes))
        HashAlgorithm.DJB2 -> longBytes(djb2(bytes))
        HashAlgorithm.SDBM -> longBytes(sdbm(bytes))
        HashAlgorithm.CRC32 -> intBytes(crc32(bytes))
        HashAlgorithm.ADLER32 -> intBytes(adler32(bytes))
        HashAlgorithm.JENKINS -> intBytes(jenkins(bytes))
        HashAlgorithm.MURMUR3_32 -> intBytes(murmur3(bytes, seed))
        HashAlgorithm.XXH32 -> intBytes(xxh32(bytes, seed))
        HashAlgorithm.MD5 -> digest("MD5", bytes)
        HashAlgorithm.SHA1 -> digest("SHA-1", bytes)
        HashAlgorithm.SHA256 -> digest("SHA-256", bytes)
        HashAlgorithm.SHA512 -> digest("SHA-512", bytes)
    }

    public fun hex(algorithm: HashAlgorithm, bytes: ByteArray, seed: Int = 0): String =
        toHex(hash(algorithm, bytes, seed))

    public fun hexOfText(algorithm: HashAlgorithm, text: String): String = hex(algorithm, text.encodeToByteArray())

    public fun sha256Hex(bytes: ByteArray): String = hex(HashAlgorithm.SHA256, bytes)

    public fun fnv1a32(bytes: ByteArray): Int {
        var hash = -375076303
        for (byte in bytes) {
            hash = hash xor (byte.toInt() and 0xFF)
            hash *= 16777619
        }
        return hash
    }

    public fun fnv1Hash32(bytes: ByteArray): Int {
        var hash = -375076303
        for (byte in bytes) {
            hash *= 16777619
            hash = hash xor (byte.toInt() and 0xFF)
        }
        return hash
    }

    public fun fnv1a64(bytes: ByteArray): Long {
        var hash = -3750763034362895579L
        for (byte in bytes) {
            hash = hash xor (byte.toLong() and 0xFF)
            hash *= 1099511628211L
        }
        return hash
    }

    public fun fnv1Hash64(bytes: ByteArray): Long {
        var hash = -3750763034362895579L
        for (byte in bytes) {
            hash *= 1099511628211L
            hash = hash xor (byte.toLong() and 0xFF)
        }
        return hash
    }

    public fun djb2(bytes: ByteArray): Long {
        var hash = 5381L
        for (byte in bytes) {
            hash = hash * 33 + (byte.toLong() and 0xFF)
        }
        return hash
    }

    public fun djb2Xor(bytes: ByteArray): Long {
        var hash = 5381L
        for (byte in bytes) {
            hash = hash * 33 xor (byte.toLong() and 0xFF)
        }
        return hash
    }

    public fun sdbm(bytes: ByteArray): Long {
        var hash = 0L
        for (byte in bytes) {
            val value = byte.toLong() and 0xFF
            hash = value + (hash shl 6) + (hash shl 16) - hash
        }
        return hash
    }

    private val crcTable: IntArray by lazy {
        IntArray(256) { index ->
            var crc = index
            repeat(8) {
                crc = if (crc and 1 != 0) (crc ushr 1) xor -306674912 else crc ushr 1
            }
            crc
        }
    }

    public fun crc32(bytes: ByteArray, initial: Int = -1): Int {
        var crc = initial
        for (byte in bytes) {
            crc = crcTable[(crc xor byte.toInt()) and 0xFF] xor (crc ushr 8)
        }
        return crc xor -1
    }

    public fun adler32(bytes: ByteArray): Int {
        val mod = 65521
        var a = 1
        var b = 0
        for (byte in bytes) {
            a = (a + (byte.toInt() and 0xFF)) % mod
            b = (b + a) % mod
        }
        return (b shl 16) or a
    }

    public fun jenkins(bytes: ByteArray): Int {
        var hash = 0
        for (byte in bytes) {
            hash += byte.toInt() and 0xFF
            hash += hash shl 10
            hash = hash xor (hash ushr 6)
        }
        hash += hash shl 3
        hash = hash xor (hash ushr 11)
        hash += hash shl 15
        return hash
    }

    /** MurmurHash3 x86 32-bit, as published by Austin Appleby (public domain algorithm). */
    public fun murmur3(bytes: ByteArray, seed: Int = 0): Int {
        val c1 = -862048943
        val c2 = 461845907
        var hash = seed
        val blocks = bytes.size / 4
        for (block in 0 until blocks) {
            var k = readIntLe(bytes, block * 4)
            k *= c1
            k = Integer.rotateLeft(k, 15)
            k *= c2
            hash = hash xor k
            hash = Integer.rotateLeft(hash, 13)
            hash = hash * 5 - 430675100
        }
        var tail = 0
        val tailStart = blocks * 4
        for (index in bytes.size - 1 downTo tailStart) {
            tail = (tail shl 8) or (bytes[index].toInt() and 0xFF)
        }
        if (bytes.size % 4 != 0) {
            tail *= c1
            tail = Integer.rotateLeft(tail, 15)
            tail *= c2
            hash = hash xor tail
        }
        hash = hash xor bytes.size
        return fmix32(hash)
    }

    private fun fmix32(value: Int): Int {
        var hash = value
        hash = hash xor (hash ushr 16)
        hash *= -2048144789
        hash = hash xor (hash ushr 13)
        hash *= -1028477387
        hash = hash xor (hash ushr 16)
        return hash
    }

    /** xxHash32, following the published xxHash specification. */
    public fun xxh32(bytes: ByteArray, seed: Int = 0): Int {
        val prime1 = -1640531535
        val prime2 = -2048144777
        val prime3 = -1028477379
        val prime4 = 668265263
        val prime5 = 374761393
        var index = 0
        var hash: Int
        if (bytes.size >= 16) {
            var v1 = seed + prime1 + prime2
            var v2 = seed + prime2
            var v3 = seed
            var v4 = seed - prime1
            while (index + 16 <= bytes.size) {
                v1 = xxRound(v1, readIntLe(bytes, index), prime1, prime2)
                v2 = xxRound(v2, readIntLe(bytes, index + 4), prime1, prime2)
                v3 = xxRound(v3, readIntLe(bytes, index + 8), prime1, prime2)
                v4 = xxRound(v4, readIntLe(bytes, index + 12), prime1, prime2)
                index += 16
            }
            hash = Integer.rotateLeft(v1, 1) + Integer.rotateLeft(v2, 7) +
                Integer.rotateLeft(v3, 12) + Integer.rotateLeft(v4, 18)
        } else {
            hash = seed + prime5
        }
        hash += bytes.size
        while (index + 4 <= bytes.size) {
            hash += readIntLe(bytes, index) * prime3
            hash = Integer.rotateLeft(hash, 17) * prime4
            index += 4
        }
        while (index < bytes.size) {
            hash += (bytes[index].toInt() and 0xFF) * prime5
            hash = Integer.rotateLeft(hash, 11) * prime1
            index++
        }
        hash = hash xor (hash ushr 15)
        hash *= prime2
        hash = hash xor (hash ushr 13)
        hash *= prime3
        hash = hash xor (hash ushr 16)
        return hash
    }

    private fun xxRound(accumulator: Int, input: Int, prime1: Int, prime2: Int): Int {
        var value = accumulator + input * prime2
        value = Integer.rotateLeft(value, 13)
        value *= prime1
        return value
    }

    public fun digest(jcaName: String, bytes: ByteArray): ByteArray = MessageDigest.getInstance(jcaName).digest(bytes)

    public fun readIntLe(bytes: ByteArray, offset: Int): Int = (bytes[offset].toInt() and 0xFF) or
        ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
        ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
        ((bytes[offset + 3].toInt() and 0xFF) shl 24)

    public fun intBytes(value: Int): ByteArray = byteArrayOf(
        (value ushr 24).toByte(),
        (value ushr 16).toByte(),
        (value ushr 8).toByte(),
        value.toByte(),
    )

    public fun longBytes(value: Long): ByteArray = ByteArray(8) { index -> (value ushr (56 - index * 8)).toByte() }

    public fun toHex(bytes: ByteArray): String =
        bytes.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

    public fun fromHex(hex: String): ByteArray {
        require(hex.length % 2 == 0) { "hex length must be even" }
        return ByteArray(hex.length / 2) { index ->
            hex.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }

    public fun toBase64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    public fun fromBase64(text: String): ByteArray = Base64.getDecoder().decode(text)

    public fun toBase64Url(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    public fun fromBase64Url(text: String): ByteArray = Base64.getUrlDecoder().decode(text)

    /** Constant-time equality for digest comparison. */
    public fun constantTimeEquals(left: ByteArray, right: ByteArray): Boolean {
        if (left.size != right.size) return false
        var diff = 0
        for (index in left.indices) {
            diff = diff or (left[index].toInt() xor right[index].toInt())
        }
        return diff == 0
    }

    /** Short fingerprint for display: first [length] hex chars of SHA-256. */
    public fun fingerprint(bytes: ByteArray, length: Int = 12): String = sha256Hex(bytes).take(length)
}

/** One leaf of a [MerkleTree]: a file path and its content hash. */
public data class MerkleLeaf(public val path: VPath, public val hashHex: String, public val sizeBytes: Long)

/** Inclusion proof: sibling hashes from leaf to root, with side flags. */
public data class MerkleProof(
    public val leaf: MerkleLeaf,
    public val siblings: List<Pair<String, Boolean>>,
    public val rootHex: String,
) {
    public fun verify(): Boolean {
        var current = leaf.hashHex
        for ((sibling, siblingIsLeft) in siblings) {
            current = if (siblingIsLeft) {
                Hashes.sha256Hex(Hashes.fromHex(sibling + current))
            } else {
                Hashes.sha256Hex(Hashes.fromHex(current + sibling))
            }
        }
        return current == rootHex
    }
}

/**
 * Merkle tree over a set of files: one root hash identifies the whole set,
 * and [proofFor] shows a single file belongs without hashing everything.
 * Odd levels duplicate the last node, the usual convention.
 */
public class MerkleTree(leaves: List<MerkleLeaf>) {
    public val leaves: List<MerkleLeaf> = leaves.sortedBy { it.path.value }

    private val levels: List<List<String>> = buildLevels(this.leaves.map { it.hashHex })

    public val rootHex: String
        get() = levels.lastOrNull()?.firstOrNull() ?: Hashes.sha256Hex(ByteArray(0))

    public val leafCount: Int get() = leaves.size

    public val height: Int get() = levels.size

    public fun proofFor(path: VPath): MerkleProof? {
        var index = leaves.indexOfFirst { it.path == path }
        if (index < 0) return null
        val siblings = ArrayList<Pair<String, Boolean>>()
        for (level in levels.dropLast(1)) {
            val siblingIndex = if (index % 2 == 0) index + 1 else index - 1
            val sibling = level.getOrElse(siblingIndex) { level[index] }
            siblings.add(sibling to (index % 2 == 1))
            index /= 2
        }
        return MerkleProof(leaves.first { it.path == path }, siblings, rootHex)
    }

    public fun contains(path: VPath, hashHex: String): Boolean = leaves.any { it.path == path && it.hashHex == hashHex }

    private fun buildLevels(hashes: List<String>): List<List<String>> {
        if (hashes.isEmpty()) return emptyList()
        val result = ArrayList<List<String>>()
        var current = hashes
        result.add(current)
        while (current.size > 1) {
            val next = ArrayList<String>()
            var index = 0
            while (index < current.size) {
                val left = current[index]
                val right = current.getOrElse(index + 1) { left }
                next.add(Hashes.sha256Hex(Hashes.fromHex(left + right)))
                index += 2
            }
            result.add(next)
            current = next
        }
        return result
    }

    public companion object {
        public fun ofFiles(files: Map<VPath, ByteArray>): MerkleTree = MerkleTree(
            files.map { (path, bytes) ->
                MerkleLeaf(path, Hashes.sha256Hex(bytes), bytes.size.toLong())
            },
        )
    }
}

/**
 * Append-only hash chain: each entry commits to the previous hash, so
 * tampering with history breaks [verify]. Used by the journaling backend.
 */
public class HashChain {
    public data class Entry(
        public val index: Long,
        public val payloadHashHex: String,
        public val previousHashHex: String,
        public val entryHashHex: String,
    )

    private val entries = ArrayList<Entry>()

    public val size: Int get() = entries.size

    public val headHashHex: String
        get() = entries.lastOrNull()?.entryHashHex ?: GENESIS

    public fun append(payload: ByteArray): Entry {
        val payloadHash = Hashes.sha256Hex(payload)
        val previous = headHashHex
        val entryHash = Hashes.sha256Hex((previous + payloadHash).encodeToByteArray())
        val entry = Entry(entries.size.toLong(), payloadHash, previous, entryHash)
        entries.add(entry)
        return entry
    }

    public fun entries(): List<Entry> = entries.toList()

    public fun verify(): Boolean {
        var previous = GENESIS
        for ((position, entry) in entries.withIndex()) {
            if (entry.index != position.toLong()) return false
            if (entry.previousHashHex != previous) return false
            val expected = Hashes.sha256Hex(
                (entry.previousHashHex + entry.payloadHashHex).encodeToByteArray(),
            )
            if (expected != entry.entryHashHex) return false
            previous = entry.entryHashHex
        }
        return true
    }

    public companion object {
        public val GENESIS: String = "0".repeat(64)
    }
}
