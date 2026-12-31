package dev.rotalexdev.anything.preview.tasks

/**
 * Content hash used for incremental task fingerprints.
 *
 * Pure Kotlin SHA-256 (FIPS 180-4): no `java.security`, no external
 * dependency, so the same fingerprint is produced on every target and the
 * value can be persisted in a cache file and compared across runs.
 */
@JvmInline
public value class ContentHash(public val hex: String) {
    init {
        require(hex.length == HEX_LENGTH && hex.all { it in '0'..'9' || it in 'a'..'f' }) {
            "ContentHash must be $HEX_LENGTH lowercase hex chars, was: $hex"
        }
    }

    /** Short form for logs, e.g. `a1b2c3d4e5f6`. */
    public fun short(length: Int = 12): String = hex.take(length.coerceIn(1, HEX_LENGTH))

    override fun toString(): String = hex

    public companion object {
        public const val HEX_LENGTH: Int = 64

        public fun of(bytes: ByteArray): ContentHash = ContentHash(Sha256.hexDigest(bytes))

        public fun of(text: String): ContentHash = of(text.encodeToByteArray())

        /**
         * Hash of several parts with unambiguous framing: each part is
         * length-prefixed, so `ofParts("ab", "c") != ofParts("a", "bc")`.
         */
        public fun ofParts(parts: List<ByteArray>): ContentHash {
            val framed = ArrayList<Byte>(parts.sumOf { it.size + LENGTH_PREFIX_BYTES })
            for (part in parts) {
                var remaining = part.size
                repeat(LENGTH_PREFIX_BYTES) {
                    framed.add((remaining and BYTE_MASK).toByte())
                    remaining = remaining ushr BITS_PER_BYTE
                }
                part.forEach { framed.add(it) }
            }
            return of(framed.toByteArray())
        }

        public fun ofParts(vararg parts: String): ContentHash = ofParts(parts.map { it.encodeToByteArray() })

        private const val LENGTH_PREFIX_BYTES: Int = 4
        private const val BYTE_MASK: Int = 0xFF
        private const val BITS_PER_BYTE: Int = 8
    }
}

private fun List<Byte>.toByteArray(): ByteArray {
    val out = ByteArray(size)
    for (index in indices) out[index] = this[index]
    return out
}

/** Streaming SHA-256 so large inputs do not need to be held twice. */
public class Sha256 {
    private val state: IntArray = INITIAL_STATE.copyOf()
    private val block: ByteArray = ByteArray(BLOCK_BYTES)
    private var blockLength: Int = 0
    private var totalLength: Long = 0
    private var finalized: Boolean = false

    public fun update(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size - offset): Sha256 {
        check(!finalized) { "Sha256 already finalized" }
        require(offset >= 0 && length >= 0 && offset + length <= bytes.size) {
            "offset/length out of bounds: offset=$offset length=$length size=${bytes.size}"
        }
        totalLength += length
        var cursor = offset
        var remaining = length
        while (remaining > 0) {
            val take = minOf(BLOCK_BYTES - blockLength, remaining)
            bytes.copyInto(block, blockLength, cursor, cursor + take)
            blockLength += take
            cursor += take
            remaining -= take
            if (blockLength == BLOCK_BYTES) {
                compress(block, 0)
                blockLength = 0
            }
        }
        return this
    }

    public fun update(text: String): Sha256 = update(text.encodeToByteArray())

    public fun digest(): ByteArray {
        check(!finalized) { "Sha256 already finalized" }
        finalized = true
        val bitLength = totalLength * BITS_PER_BYTE
        // Padding: 0x80, zeros, then 64-bit big-endian bit length.
        val paddingZeros =
            if (blockLength < LENGTH_FIELD_OFFSET) {
                LENGTH_FIELD_OFFSET - blockLength - 1
            } else {
                BLOCK_BYTES + LENGTH_FIELD_OFFSET - blockLength - 1
            }
        val tail = ByteArray(1 + paddingZeros + LENGTH_FIELD_BYTES)
        tail[0] = PADDING_FIRST_BYTE
        for (index in 0 until LENGTH_FIELD_BYTES) {
            val shift = (LENGTH_FIELD_BYTES - 1 - index) * BITS_PER_BYTE
            tail[1 + paddingZeros + index] = (bitLength ushr shift).toByte()
        }
        // Feed padding through the same block machinery without touching totalLength.
        var cursor = 0
        while (cursor < tail.size) {
            val take = minOf(BLOCK_BYTES - blockLength, tail.size - cursor)
            tail.copyInto(block, blockLength, cursor, cursor + take)
            blockLength += take
            cursor += take
            if (blockLength == BLOCK_BYTES) {
                compress(block, 0)
                blockLength = 0
            }
        }
        val out = ByteArray(DIGEST_BYTES)
        for (word in state.indices) {
            for (index in 0 until Int.SIZE_BYTES) {
                val shift = (Int.SIZE_BYTES - 1 - index) * BITS_PER_BYTE
                out[word * Int.SIZE_BYTES + index] = (state[word] ushr shift).toByte()
            }
        }
        return out
    }

    public fun hexDigest(): String = digest().toHex()

    private fun compress(data: ByteArray, offset: Int) {
        val w = IntArray(SCHEDULE_WORDS)
        for (index in 0 until BLOCK_WORDS) {
            val base = offset + index * Int.SIZE_BYTES
            w[index] =
                ((data[base].toInt() and BYTE_MASK) shl 24) or
                ((data[base + 1].toInt() and BYTE_MASK) shl 16) or
                ((data[base + 2].toInt() and BYTE_MASK) shl 8) or
                (data[base + 3].toInt() and BYTE_MASK)
        }
        for (index in BLOCK_WORDS until SCHEDULE_WORDS) {
            val s0 = w[index - 15].rotateRight(7) xor w[index - 15].rotateRight(18) xor (w[index - 15] ushr 3)
            val s1 = w[index - 2].rotateRight(17) xor w[index - 2].rotateRight(19) xor (w[index - 2] ushr 10)
            w[index] = w[index - 16] + s0 + w[index - 7] + s1
        }
        var a = state[0]
        var b = state[1]
        var c = state[2]
        var d = state[3]
        var e = state[4]
        var f = state[5]
        var g = state[6]
        var h = state[7]
        for (index in 0 until SCHEDULE_WORDS) {
            val sum1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
            val choice = (e and f) xor (e.inv() and g)
            val temp1 = h + sum1 + choice + ROUND_CONSTANTS[index] + w[index]
            val sum0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
            val majority = (a and b) xor (a and c) xor (b and c)
            val temp2 = sum0 + majority
            h = g
            g = f
            f = e
            e = d + temp1
            d = c
            c = b
            b = a
            a = temp1 + temp2
        }
        state[0] += a
        state[1] += b
        state[2] += c
        state[3] += d
        state[4] += e
        state[5] += f
        state[6] += g
        state[7] += h
    }

    public companion object {
        public fun hexDigest(bytes: ByteArray): String = Sha256().update(bytes).hexDigest()

        private const val BLOCK_BYTES: Int = 64
        private const val BLOCK_WORDS: Int = 16
        private const val SCHEDULE_WORDS: Int = 64
        private const val DIGEST_BYTES: Int = 32
        private const val LENGTH_FIELD_BYTES: Int = 8
        private const val LENGTH_FIELD_OFFSET: Int = BLOCK_BYTES - LENGTH_FIELD_BYTES
        private const val BITS_PER_BYTE: Int = 8
        private const val BYTE_MASK: Int = 0xFF
        private const val PADDING_FIRST_BYTE: Byte = -128

        private val INITIAL_STATE: IntArray =
            intArrayOf(
                0x6a09e667,
                0xbb67ae85.toInt(),
                0x3c6ef372,
                0xa54ff53a.toInt(),
                0x510e527f,
                0x9b05688c.toInt(),
                0x1f83d9ab,
                0x5be0cd19,
            )

        private val ROUND_CONSTANTS: IntArray =
            intArrayOf(
                0x428a2f98, 0x71374491, 0xb5c0fbcf.toInt(), 0xe9b5dba5.toInt(),
                0x3956c25b, 0x59f111f1, 0x923f82a4.toInt(), 0xab1c5ed5.toInt(),
                0xd807aa98.toInt(), 0x12835b01, 0x243185be, 0x550c7dc3,
                0x72be5d74, 0x80deb1fe.toInt(), 0x9bdc06a7.toInt(), 0xc19bf174.toInt(),
                0xe49b69c1.toInt(), 0xefbe4786.toInt(), 0x0fc19dc6, 0x240ca1cc,
                0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
                0x983e5152.toInt(), 0xa831c66d.toInt(), 0xb00327c8.toInt(), 0xbf597fc7.toInt(),
                0xc6e00bf3.toInt(), 0xd5a79147.toInt(), 0x06ca6351, 0x14292967,
                0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13,
                0x650a7354, 0x766a0abb, 0x81c2c92e.toInt(), 0x92722c85.toInt(),
                0xa2bfe8a1.toInt(), 0xa81a664b.toInt(), 0xc24b8b70.toInt(), 0xc76c51a3.toInt(),
                0xd192e819.toInt(), 0xd6990624.toInt(), 0xf40e3585.toInt(), 0x106aa070,
                0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5,
                0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
                0x748f82ee, 0x78a5636f, 0x84c87814.toInt(), 0x8cc70208.toInt(),
                0x90befffa.toInt(), 0xa4506ceb.toInt(), 0xbef9a3f7.toInt(), 0xc67178f2.toInt(),
            )
    }
}

private val HEX_DIGITS: CharArray = "0123456789abcdef".toCharArray()

internal fun ByteArray.toHex(): String {
    val out = StringBuilder(size * 2)
    for (byte in this) {
        val value = byte.toInt() and 0xFF
        out.append(HEX_DIGITS[value ushr 4])
        out.append(HEX_DIGITS[value and 0x0F])
    }
    return out.toString()
}
