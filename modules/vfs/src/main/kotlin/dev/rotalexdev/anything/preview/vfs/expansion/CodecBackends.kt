package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VfsException
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/*
 * Codec backends: bytes are transformed before storage and restored on
 * read. Compression for snapshots, Base64/Hex for text-only transports,
 * text normalization for sources, a checksum trailer for integrity, and
 * AES-GCM encryption with a password-derived key for private overlays.
 */

/** GZIP-compressed storage; already-compressed formats are stored raw with a marker. */
public class GzipVfs(delegate: VirtualFileSystem, public val minSizeToCompress: Int = 256) : CodecVfs(delegate) {
    override fun encode(path: VPath, bytes: ByteArray): ByteArray {
        if (bytes.size < minSizeToCompress || !MimeCatalog.isCompressible(path)) {
            return byteArrayOf(RAW_MARKER) + bytes
        }
        val buffer = ByteArrayOutputStream()
        GZIPOutputStream(buffer).use { it.write(bytes) }
        val compressed = buffer.toByteArray()
        return if (compressed.size + 1 < bytes.size) {
            byteArrayOf(GZIP_MARKER) + compressed
        } else {
            byteArrayOf(RAW_MARKER) + bytes
        }
    }

    override fun decode(path: VPath, bytes: ByteArray): ByteArray {
        if (bytes.isEmpty()) return bytes
        val body = bytes.copyOfRange(1, bytes.size)
        return when (bytes[0]) {
            RAW_MARKER -> body
            GZIP_MARKER -> GZIPInputStream(ByteArrayInputStream(body)).use { it.readBytes() }
            else -> throw VfsException("CORRUPT at $path: unknown gzip marker ${bytes[0]}")
        }
    }

    public companion object {
        public const val RAW_MARKER: Byte = 0
        public const val GZIP_MARKER: Byte = 1
    }
}

/** Raw DEFLATE storage with configurable level (0 = stored, 9 = best). */
public class DeflateVfs(delegate: VirtualFileSystem, public val level: Int = Deflater.BEST_COMPRESSION) :
    CodecVfs(delegate) {
    init {
        require(level in 0..9) { "level must be 0..9" }
    }

    override fun encode(path: VPath, bytes: ByteArray): ByteArray {
        val deflater = Deflater(level)
        deflater.setInput(bytes)
        deflater.finish()
        val buffer = ByteArray(bytes.size + 64)
        val written = deflater.deflate(buffer)
        deflater.end()
        val header = Hashes.intBytes(bytes.size)
        return header + buffer.copyOf(written)
    }

    override fun decode(path: VPath, bytes: ByteArray): ByteArray {
        if (bytes.size < 4) throw VfsException("CORRUPT at $path: deflate header missing")
        val expectedSize = Hashes.readIntLe(
            byteArrayOf(bytes[3], bytes[2], bytes[1], bytes[0]),
            0,
        )
        val inflater = Inflater()
        inflater.setInput(bytes, 4, bytes.size - 4)
        val output = ByteArray(expectedSize)
        val read = inflater.inflate(output)
        inflater.end()
        if (read != expectedSize) {
            throw VfsException("CORRUPT at $path: inflated $read of $expectedSize bytes")
        }
        return output
    }
}

/** Base64 text storage, for transports or stores that only hold text. */
public class Base64Vfs(delegate: VirtualFileSystem, public val lineWidth: Int = 76) : CodecVfs(delegate) {
    override fun encode(path: VPath, bytes: ByteArray): ByteArray {
        val encoded = Base64.getEncoder().encodeToString(bytes)
        if (lineWidth <= 0) return encoded.encodeToByteArray()
        return encoded.chunked(lineWidth).joinToString("\n").encodeToByteArray()
    }

    override fun decode(path: VPath, bytes: ByteArray): ByteArray {
        val text = bytes.decodeToString().filter { !it.isWhitespace() }
        return try {
            Base64.getDecoder().decode(text)
        } catch (failure: IllegalArgumentException) {
            throw VfsException("CORRUPT at $path: invalid Base64 (${failure.message})")
        }
    }
}

/** Hex text storage; verbose but diff-friendly for small binary blobs. */
public class HexVfs(delegate: VirtualFileSystem) : CodecVfs(delegate) {
    override fun encode(path: VPath, bytes: ByteArray): ByteArray =
        Hashes.toHex(bytes).chunked(64).joinToString("\n").encodeToByteArray()

    override fun decode(path: VPath, bytes: ByteArray): ByteArray {
        val text = bytes.decodeToString().filter { !it.isWhitespace() }
        return try {
            Hashes.fromHex(text)
        } catch (failure: NumberFormatException) {
            throw VfsException("CORRUPT at $path: invalid hex (${failure.message})")
        }
    }
}

/** Options for [TextNormalizingVfs]. */
public data class TextNormalization(
    public val lineEnding: LineEnding = LineEnding.LF,
    public val stripTrailingWhitespace: Boolean = true,
    public val ensureFinalNewline: Boolean = true,
    public val expandTabs: Boolean = false,
    public val tabWidth: Int = 4,
    public val onlyTextLike: Boolean = true,
)

/**
 * Normalizes text files on write (line endings, trailing whitespace, final
 * newline, optional tab expansion) so diffs and previews see canonical
 * sources. Binary files pass through untouched.
 */
public class TextNormalizingVfs(
    delegate: VirtualFileSystem,
    public val options: TextNormalization = TextNormalization(),
) : CodecVfs(delegate) {
    override fun encode(path: VPath, bytes: ByteArray): ByteArray {
        if (options.onlyTextLike && !MimeCatalog.isTextLike(path)) return bytes
        if (!TextEncoding.looksLikeText(bytes) && bytes.isNotEmpty()) return bytes
        var text = TextEncoding.decodeLenient(bytes)
        if (options.expandTabs) text = TextEncoding.expandTabs(text, options.tabWidth)
        if (options.stripTrailingWhitespace) {
            text = TextEncoding.stripTrailingWhitespace(text)
        }
        text = TextEncoding.normalizeLineEndings(text, options.lineEnding)
        if (options.ensureFinalNewline && text.isNotEmpty()) {
            val ending = options.lineEnding.sequence
            if (!text.endsWith(ending)) text += ending
        }
        return text.encodeToByteArray()
    }

    override fun decode(path: VPath, bytes: ByteArray): ByteArray = bytes
}

/**
 * Appends a CRC-32 + length trailer to every file and verifies it on read,
 * turning silent storage corruption into a loud [VfsException].
 */
public class ChecksumVfs(delegate: VirtualFileSystem) : CodecVfs(delegate) {
    private var verifiedReads: Long = 0
    private var corruptReads: Long = 0

    public val verifiedReadCount: Long get() = synchronized(this) { verifiedReads }

    public val corruptReadCount: Long get() = synchronized(this) { corruptReads }

    override fun encode(path: VPath, bytes: ByteArray): ByteArray {
        val trailer = Hashes.intBytes(Hashes.crc32(bytes)) + Hashes.intBytes(bytes.size)
        return bytes + trailer
    }

    override fun decode(path: VPath, bytes: ByteArray): ByteArray {
        if (bytes.size < TRAILER_SIZE) {
            synchronized(this) { corruptReads++ }
            throw VfsException("CORRUPT at $path: checksum trailer missing")
        }
        val body = bytes.copyOfRange(0, bytes.size - TRAILER_SIZE)
        val trailer = bytes.copyOfRange(bytes.size - TRAILER_SIZE, bytes.size)
        val expectedCrc = readBigEndianInt(trailer, 0)
        val expectedSize = readBigEndianInt(trailer, 4)
        if (expectedSize != body.size || expectedCrc != Hashes.crc32(body)) {
            synchronized(this) { corruptReads++ }
            throw VfsException("CORRUPT at $path: checksum mismatch")
        }
        synchronized(this) { verifiedReads++ }
        return body
    }

    /** Verifies every file under [root]; returns paths that fail. */
    public fun verifyAll(root: VPath = VPath.ROOT): List<VPath> {
        val corrupt = ArrayList<VPath>()
        for (stat in walk(root)) {
            try {
                read(stat.path)
            } catch (failure: VfsException) {
                corrupt.add(stat.path)
            }
        }
        return corrupt
    }

    private fun readBigEndianInt(bytes: ByteArray, offset: Int): Int = ((bytes[offset].toInt() and 0xFF) shl 24) or
        ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
        ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
        (bytes[offset + 3].toInt() and 0xFF)

    public companion object {
        public const val TRAILER_SIZE: Int = 8
    }
}

/** Key derivation parameters for [EncryptedVfs]. */
public data class EncryptionConfig(
    public val iterations: Int = 120_000,
    public val keyBits: Int = 256,
    public val saltBytes: Int = 16,
    public val ivBytes: Int = 12,
) {
    init {
        require(iterations >= 1_000) { "iterations must be >= 1000" }
        require(keyBits == 128 || keyBits == 192 || keyBits == 256) {
            "keyBits must be 128, 192 or 256"
        }
    }
}

/**
 * AES-GCM encrypted storage. Each file gets a fresh salt and IV; the key is
 * derived from the password with PBKDF2-HMAC-SHA256. Layout per file:
 * magic `RVE1`, salt, IV, ciphertext+tag. Wrong passwords and tampering
 * surface as CORRUPT errors, never as garbage plaintext.
 */
public class EncryptedVfs(
    delegate: VirtualFileSystem,
    private val password: CharArray,
    public val config: EncryptionConfig = EncryptionConfig(),
) : CodecVfs(delegate) {
    private val random = SecureRandom()

    override fun encode(path: VPath, bytes: ByteArray): ByteArray {
        val salt = ByteArray(config.saltBytes).also { random.nextBytes(it) }
        val iv = ByteArray(config.ivBytes).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.ENCRYPT_MODE,
            deriveKey(salt),
            GCMParameterSpec(TAG_BITS, iv),
        )
        cipher.updateAAD(path.value.encodeToByteArray())
        val ciphertext = cipher.doFinal(bytes)
        return MAGIC + salt + iv + ciphertext
    }

    override fun decode(path: VPath, bytes: ByteArray): ByteArray {
        val headerSize = MAGIC.size + config.saltBytes + config.ivBytes
        if (bytes.size < headerSize || !bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            throw VfsException("CORRUPT at $path: not an encrypted file")
        }
        val salt = bytes.copyOfRange(MAGIC.size, MAGIC.size + config.saltBytes)
        val iv = bytes.copyOfRange(MAGIC.size + config.saltBytes, headerSize)
        val ciphertext = bytes.copyOfRange(headerSize, bytes.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            deriveKey(salt),
            GCMParameterSpec(TAG_BITS, iv),
        )
        cipher.updateAAD(path.value.encodeToByteArray())
        return try {
            cipher.doFinal(ciphertext)
        } catch (failure: Exception) {
            throw VfsException("CORRUPT at $path: decryption failed (wrong password or tampered)")
        }
    }

    /** True when stored bytes at [path] carry the encryption magic. */
    public fun isEncrypted(path: VPath): Boolean {
        val stored = delegate.read(path) ?: return false
        return stored.size >= MAGIC.size &&
            stored.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)
    }

    private fun deriveKey(salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, config.iterations, config.keyBits)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }

    public companion object {
        public const val TRANSFORMATION: String = "AES/GCM/NoPadding"
        public const val TAG_BITS: Int = 128
        private val MAGIC: ByteArray = "RVE1".encodeToByteArray()
    }
}
