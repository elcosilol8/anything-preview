package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath

/*
 * Content sniffing and text encoding detection, companion to [MimeCatalog].
 */

/**
 * One magic-byte signature: hex prefix expected at [offset].
 */
public data class MagicSignature(
    public val name: String,
    public val mimeType: String,
    public val hexPrefix: String,
    public val category: FileCategory,
    public val offset: Int = 0,
) {
    public val prefixBytes: ByteArray
        get() = ByteArray(hexPrefix.length / 2) { index ->
            hexPrefix.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }

    public fun matches(bytes: ByteArray): Boolean {
        val prefix = prefixBytes
        if (bytes.size < offset + prefix.size) return false
        for (index in prefix.indices) {
            if (bytes[offset + index] != prefix[index]) return false
        }
        return true
    }
}

/**
 * Magic-byte signatures checked by [ContentSniffer]; offset is 0 unless noted.
 */
internal object MagicSignatures {
    public val signatures: List<MagicSignature> = listOf(
        MagicSignature(
            name = "PNG",
            mimeType = "image/png",
            hexPrefix = "89504E470D0A1A0A",
            category = FileCategory.IMAGE,
            offset = 0,
        ),
        MagicSignature(
            name = "JPEG",
            mimeType = "image/jpeg",
            hexPrefix = "FFD8FF",
            category = FileCategory.IMAGE,
            offset = 0,
        ),
        MagicSignature(
            name = "GIF87",
            mimeType = "image/gif",
            hexPrefix = "474946383761",
            category = FileCategory.IMAGE,
            offset = 0,
        ),
        MagicSignature(
            name = "GIF89",
            mimeType = "image/gif",
            hexPrefix = "474946383961",
            category = FileCategory.IMAGE,
            offset = 0,
        ),
        MagicSignature(
            name = "BMP",
            mimeType = "image/bmp",
            hexPrefix = "424D",
            category = FileCategory.IMAGE,
            offset = 0,
        ),
        MagicSignature(
            name = "ICO",
            mimeType = "image/x-icon",
            hexPrefix = "00000100",
            category = FileCategory.IMAGE,
            offset = 0,
        ),
        MagicSignature(
            name = "TIFF-LE",
            mimeType = "image/tiff",
            hexPrefix = "49492A00",
            category = FileCategory.IMAGE,
            offset = 0,
        ),
        MagicSignature(
            name = "TIFF-BE",
            mimeType = "image/tiff",
            hexPrefix = "4D4D002A",
            category = FileCategory.IMAGE,
            offset = 0,
        ),
        MagicSignature(
            name = "PDF",
            mimeType = "application/pdf",
            hexPrefix = "25504446",
            category = FileCategory.DOC,
            offset = 0,
        ),
        MagicSignature(
            name = "ZIP",
            mimeType = "application/zip",
            hexPrefix = "504B0304",
            category = FileCategory.ARCHIVE,
            offset = 0,
        ),
        MagicSignature(
            name = "ZIP-EMPTY",
            mimeType = "application/zip",
            hexPrefix = "504B0506",
            category = FileCategory.ARCHIVE,
            offset = 0,
        ),
        MagicSignature(
            name = "GZIP",
            mimeType = "application/gzip",
            hexPrefix = "1F8B",
            category = FileCategory.ARCHIVE,
            offset = 0,
        ),
        MagicSignature(
            name = "BZIP2",
            mimeType = "application/x-bzip2",
            hexPrefix = "425A68",
            category = FileCategory.ARCHIVE,
            offset = 0,
        ),
        MagicSignature(
            name = "XZ",
            mimeType = "application/x-xz",
            hexPrefix = "FD377A585A00",
            category = FileCategory.ARCHIVE,
            offset = 0,
        ),
        MagicSignature(
            name = "7Z",
            mimeType = "application/x-7z-compressed",
            hexPrefix = "377ABCAF271C",
            category = FileCategory.ARCHIVE,
            offset = 0,
        ),
        MagicSignature(
            name = "RAR",
            mimeType = "application/vnd.rar",
            hexPrefix = "526172211A0700",
            category = FileCategory.ARCHIVE,
            offset = 0,
        ),
        MagicSignature(
            name = "ZSTD",
            mimeType = "application/zstd",
            hexPrefix = "28B52FFD",
            category = FileCategory.ARCHIVE,
            offset = 0,
        ),
        MagicSignature(
            name = "ELF",
            mimeType = "application/x-executable",
            hexPrefix = "7F454C46",
            category = FileCategory.BINARY,
            offset = 0,
        ),
        MagicSignature(
            name = "MACH-O-32",
            mimeType = "application/x-mach-binary",
            hexPrefix = "FEEDFACE",
            category = FileCategory.BINARY,
            offset = 0,
        ),
        MagicSignature(
            name = "MACH-O-64",
            mimeType = "application/x-mach-binary",
            hexPrefix = "FEEDFACF",
            category = FileCategory.BINARY,
            offset = 0,
        ),
        MagicSignature(
            name = "DEX",
            mimeType = "application/octet-stream",
            hexPrefix = "6465780A",
            category = FileCategory.BINARY,
            offset = 0,
        ),
        MagicSignature(
            name = "WASM",
            mimeType = "application/wasm",
            hexPrefix = "0061736D",
            category = FileCategory.BINARY,
            offset = 0,
        ),
        MagicSignature(
            name = "CLASS",
            mimeType = "application/java-vm",
            hexPrefix = "CAFEBABE",
            category = FileCategory.BINARY,
            offset = 0,
        ),
        MagicSignature(
            name = "SQLITE",
            mimeType = "application/vnd.sqlite3",
            hexPrefix = "53514C69746520666F726D6174203300",
            category = FileCategory.DATA,
            offset = 0,
        ),
        MagicSignature(
            name = "MP3-ID3",
            mimeType = "audio/mpeg",
            hexPrefix = "494433",
            category = FileCategory.AUDIO,
            offset = 0,
        ),
        MagicSignature(
            name = "FLAC",
            mimeType = "audio/flac",
            hexPrefix = "664C6143",
            category = FileCategory.AUDIO,
            offset = 0,
        ),
        MagicSignature(
            name = "OGG",
            mimeType = "audio/ogg",
            hexPrefix = "4F676753",
            category = FileCategory.AUDIO,
            offset = 0,
        ),
        MagicSignature(
            name = "WAV",
            mimeType = "audio/wav",
            hexPrefix = "52494646",
            category = FileCategory.AUDIO,
            offset = 0,
        ),
        MagicSignature(
            name = "MIDI",
            mimeType = "audio/midi",
            hexPrefix = "4D546864",
            category = FileCategory.AUDIO,
            offset = 0,
        ),
        MagicSignature(
            name = "TTF",
            mimeType = "font/ttf",
            hexPrefix = "00010000",
            category = FileCategory.FONT,
            offset = 0,
        ),
        MagicSignature(
            name = "OTF",
            mimeType = "font/otf",
            hexPrefix = "4F54544F",
            category = FileCategory.FONT,
            offset = 0,
        ),
        MagicSignature(
            name = "WOFF",
            mimeType = "font/woff",
            hexPrefix = "774F4646",
            category = FileCategory.FONT,
            offset = 0,
        ),
        MagicSignature(
            name = "WOFF2",
            mimeType = "font/woff2",
            hexPrefix = "774F4632",
            category = FileCategory.FONT,
            offset = 0,
        ),
        MagicSignature(
            name = "PARQUET",
            mimeType = "application/vnd.apache.parquet",
            hexPrefix = "50415231",
            category = FileCategory.DATA,
            offset = 0,
        ),
        MagicSignature(
            name = "GLB",
            mimeType = "model/gltf-binary",
            hexPrefix = "676C5446",
            category = FileCategory.BINARY,
            offset = 0,
        ),
        MagicSignature(
            name = "PSD",
            mimeType = "image/vnd.adobe.photoshop",
            hexPrefix = "38425053",
            category = FileCategory.IMAGE,
            offset = 0,
        ),
        MagicSignature(
            name = "AVIF",
            mimeType = "image/avif",
            hexPrefix = "000000186674797061766966",
            category = FileCategory.IMAGE,
            offset = 0,
        ),
        MagicSignature(
            name = "WEBP",
            mimeType = "image/webp",
            hexPrefix = "52494646",
            category = FileCategory.IMAGE,
            offset = 0,
        ),
        MagicSignature(
            name = "TAR-USTAR",
            mimeType = "application/x-tar",
            hexPrefix = "7573746172",
            category = FileCategory.ARCHIVE,
            offset = 257,
        ),
    )
}

/** Result of sniffing content bytes, independent of the file name. */
public data class SniffResult(
    public val mimeType: String,
    public val category: FileCategory,
    public val signatureName: String?,
    public val confidence: Double,
)

/**
 * Magic-byte content sniffing. RIFF containers (WebP/WAV) and ISO-BMFF
 * (MP4/MOV/AVIF) need a second look at bytes 8..12, handled explicitly.
 */
public object ContentSniffer {
    public fun sniff(bytes: ByteArray): SniffResult {
        riffKind(bytes)?.let { return it }
        isoBmffKind(bytes)?.let { return it }
        val signature = MagicSignatures.signatures
            .filter { it.name != "WEBP" && it.name != "WAV" }
            .maxByOrNull { if (it.matches(bytes)) it.hexPrefix.length else -1 }
        if (signature != null && signature.matches(bytes)) {
            return SniffResult(signature.mimeType, signature.category, signature.name, 1.0)
        }
        return when {
            bytes.isEmpty() -> SniffResult("application/x-empty", FileCategory.UNKNOWN, null, 1.0)
            TextEncoding.looksLikeText(bytes) ->
                SniffResult("text/plain", FileCategory.DOC, null, 0.6)
            else -> SniffResult("application/octet-stream", FileCategory.BINARY, null, 0.5)
        }
    }

    /** True when the sniffed type disagrees with the extension-implied type. */
    public fun extensionMismatch(path: VPath, bytes: ByteArray): Boolean {
        val declared = MimeCatalog.forPath(path) ?: return false
        val sniffed = sniff(bytes)
        if (sniffed.signatureName == null) return false
        return sniffed.mimeType != declared.mimeType
    }

    private fun riffKind(bytes: ByteArray): SniffResult? {
        if (bytes.size < 12) return null
        if (!bytes.asciiAt(0, "RIFF")) return null
        return when {
            bytes.asciiAt(8, "WEBP") -> SniffResult("image/webp", FileCategory.IMAGE, "WEBP", 1.0)
            bytes.asciiAt(8, "WAVE") -> SniffResult("audio/wav", FileCategory.AUDIO, "WAV", 1.0)
            bytes.asciiAt(8, "AVI ") -> SniffResult("video/x-msvideo", FileCategory.VIDEO, "AVI", 1.0)
            else -> null
        }
    }

    private fun isoBmffKind(bytes: ByteArray): SniffResult? {
        if (bytes.size < 12 || !bytes.asciiAt(4, "ftyp")) return null
        val brand = bytes.asciiSlice(8, 12)
        return when (brand) {
            "avif", "avis" -> SniffResult("image/avif", FileCategory.IMAGE, "AVIF", 1.0)
            "heic", "heix", "mif1" -> SniffResult("image/heic", FileCategory.IMAGE, "HEIC", 1.0)
            "qt  " -> SniffResult("video/quicktime", FileCategory.VIDEO, "MOV", 1.0)
            "M4A " -> SniffResult("audio/mp4", FileCategory.AUDIO, "M4A", 1.0)
            else -> SniffResult("video/mp4", FileCategory.VIDEO, "MP4", 0.9)
        }
    }

    private fun ByteArray.asciiAt(offset: Int, text: String): Boolean {
        if (size < offset + text.length) return false
        for (index in text.indices) {
            if (this[offset + index] != text[index].code.toByte()) return false
        }
        return true
    }

    private fun ByteArray.asciiSlice(from: Int, to: Int): String = copyOfRange(from, minOf(to, size)).decodeToString()
}

public enum class TextCharset(public val label: String) {
    UTF_8("UTF-8"),
    UTF_16_LE("UTF-16LE"),
    UTF_16_BE("UTF-16BE"),
    UTF_32_LE("UTF-32LE"),
    UTF_32_BE("UTF-32BE"),
    ASCII("US-ASCII"),
    LATIN_1("ISO-8859-1"),
    UNKNOWN("unknown"),
    ;

    public val isUnicode: Boolean get() = this != ASCII && this != LATIN_1 && this != UNKNOWN
}

public enum class LineEnding(public val label: String, public val sequence: String) {
    LF("LF", "\n"),
    CRLF("CRLF", "\r\n"),
    CR("CR", "\r"),
    MIXED("mixed", "\n"),
    NONE("none", "\n"),
}

public data class EncodingReport(
    public val charset: TextCharset,
    public val hasBom: Boolean,
    public val lineEnding: LineEnding,
    public val binaryRatio: Double,
    public val validUtf8: Boolean,
) {
    public val isText: Boolean get() = binaryRatio < 0.05 && charset != TextCharset.UNKNOWN
}

/**
 * Text encoding detection and normalization: BOM sniffing, strict UTF-8
 * validation, UTF-16 decoding, line-ending analysis and conversion.
 */
public object TextEncoding {
    public fun detect(bytes: ByteArray): EncodingReport {
        val bom = bomCharset(bytes)
        val validUtf8 = isValidUtf8(bytes)
        val charset = when {
            bom != null -> bom
            bytes.all { it.toInt() in 0..127 } -> TextCharset.ASCII
            validUtf8 -> TextCharset.UTF_8
            looksLikeUtf16(bytes) -> TextCharset.UTF_16_LE
            binaryRatio(bytes) < 0.05 -> TextCharset.LATIN_1
            else -> TextCharset.UNKNOWN
        }
        return EncodingReport(
            charset = charset,
            hasBom = bom != null,
            lineEnding = lineEndingOf(decodeLenient(bytes, charset)),
            binaryRatio = binaryRatio(bytes),
            validUtf8 = validUtf8,
        )
    }

    public fun bomCharset(bytes: ByteArray): TextCharset? = when {
        startsWith(bytes, 0xEF, 0xBB, 0xBF) -> TextCharset.UTF_8
        startsWith(bytes, 0xFF, 0xFE, 0x00, 0x00) -> TextCharset.UTF_32_LE
        startsWith(bytes, 0x00, 0x00, 0xFE, 0xFF) -> TextCharset.UTF_32_BE
        startsWith(bytes, 0xFF, 0xFE) -> TextCharset.UTF_16_LE
        startsWith(bytes, 0xFE, 0xFF) -> TextCharset.UTF_16_BE
        else -> null
    }

    public fun bomLength(charset: TextCharset): Int = when (charset) {
        TextCharset.UTF_8 -> 3
        TextCharset.UTF_16_LE, TextCharset.UTF_16_BE -> 2
        TextCharset.UTF_32_LE, TextCharset.UTF_32_BE -> 4
        else -> 0
    }

    /** Strict UTF-8 validation: rejects overlong forms and surrogates. */
    public fun isValidUtf8(bytes: ByteArray): Boolean {
        var i = 0
        while (i < bytes.size) {
            val first = bytes[i].toInt() and 0xFF
            val extra = when {
                first < 0x80 -> 0
                first in 0xC2..0xDF -> 1
                first in 0xE0..0xEF -> 2
                first in 0xF0..0xF4 -> 3
                else -> return false
            }
            if (i + extra >= bytes.size && extra > 0) return false
            for (k in 1..extra) {
                val cont = bytes[i + k].toInt() and 0xFF
                if (cont !in 0x80..0xBF) return false
            }
            if (extra >= 2 && !validSecondByte(first, bytes[i + 1])) {
                return false
            }
            i += extra + 1
        }
        return true
    }

    /** Overlong/surrogate/out-of-range guards on the second byte. */
    private fun validSecondByte(first: Int, secondByte: Byte): Boolean {
        val second = secondByte.toInt() and 0xFF
        return when (first) {
            0xE0 -> second >= 0xA0
            0xED -> second <= 0x9F
            0xF0 -> second >= 0x90
            0xF4 -> second <= 0x8F
            else -> true
        }
    }

    public fun looksLikeUtf16(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        var zeroOdd = 0
        var pairs = 0
        var i = 0
        while (i + 1 < bytes.size && pairs < 64) {
            if (bytes[i + 1].toInt() == 0 && bytes[i].toInt() != 0) zeroOdd++
            pairs++
            i += 2
        }
        return pairs > 0 && zeroOdd * 2 > pairs
    }

    /** Fraction of bytes that are NUL or non-whitespace control characters. */
    public fun binaryRatio(bytes: ByteArray): Double {
        if (bytes.isEmpty()) return 0.0
        val sample = minOf(bytes.size, 8192)
        var binary = 0
        for (index in 0 until sample) {
            val value = bytes[index].toInt() and 0xFF
            val isControl = value < 32 && value != 9 && value != 10 && value != 13
            if (isControl || value == 127) binary++
        }
        return binary.toDouble() / sample.toDouble()
    }

    public fun looksLikeText(bytes: ByteArray): Boolean = bytes.isNotEmpty() && binaryRatio(bytes) < 0.05

    public fun decodeLenient(bytes: ByteArray, charset: TextCharset = detect(bytes).charset): String {
        val skip = if (bomCharset(bytes) == charset) bomLength(charset) else 0
        val body = if (skip > 0 && bytes.size >= skip) bytes.copyOfRange(skip, bytes.size) else bytes
        return when (charset) {
            TextCharset.UTF_16_LE -> decodeUtf16(body, littleEndian = true)
            TextCharset.UTF_16_BE -> decodeUtf16(body, littleEndian = false)
            TextCharset.LATIN_1 -> body.map { (it.toInt() and 0xFF).toChar() }.joinToString("")
            else -> body.decodeToString()
        }
    }

    public fun decodeUtf16(bytes: ByteArray, littleEndian: Boolean): String {
        val out = StringBuilder()
        var i = 0
        while (i + 1 < bytes.size) {
            val low = bytes[i].toInt() and 0xFF
            val high = bytes[i + 1].toInt() and 0xFF
            val unit = if (littleEndian) low or (high shl 8) else high or (low shl 8)
            out.append(unit.toChar())
            i += 2
        }
        return out.toString()
    }

    public fun encodeUtf16(text: String, littleEndian: Boolean, bom: Boolean = true): ByteArray {
        val out = ArrayList<Byte>()
        if (bom) {
            if (littleEndian) {
                out.add(0xFF.toByte())
                out.add(0xFE.toByte())
            } else {
                out.add(0xFE.toByte())
                out.add(0xFF.toByte())
            }
        }
        for (ch in text) {
            val unit = ch.code
            if (littleEndian) {
                out.add((unit and 0xFF).toByte())
                out.add((unit shr 8).toByte())
            } else {
                out.add((unit shr 8).toByte())
                out.add((unit and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }

    public fun lineEndingOf(text: String): LineEnding {
        var lf = 0
        var crlf = 0
        var cr = 0
        var i = 0
        while (i < text.length) {
            when (text[i]) {
                '\r' -> if (i + 1 < text.length && text[i + 1] == '\n') {
                    crlf++
                    i++
                } else {
                    cr++
                }
                '\n' -> lf++
            }
            i++
        }
        val kinds = listOf(lf, crlf, cr).count { it > 0 }
        return when {
            kinds == 0 -> LineEnding.NONE
            kinds > 1 -> LineEnding.MIXED
            crlf > 0 -> LineEnding.CRLF
            cr > 0 -> LineEnding.CR
            else -> LineEnding.LF
        }
    }

    public fun normalizeLineEndings(text: String, target: LineEnding = LineEnding.LF): String {
        val unified = text.replace("\r\n", "\n").replace('\r', '\n')
        return when (target) {
            LineEnding.CRLF -> unified.replace("\n", "\r\n")
            LineEnding.CR -> unified.replace("\n", "\r")
            else -> unified
        }
    }

    public fun countLines(text: String): Int =
        if (text.isEmpty()) 0 else text.count { it == '\n' } + if (text.endsWith("\n")) 0 else 1

    public fun hasFinalNewline(text: String): Boolean = text.isEmpty() || text.endsWith("\n")

    public fun ensureFinalNewline(text: String): String = if (hasFinalNewline(text)) text else text + "\n"

    public fun stripTrailingWhitespace(text: String): String = text.lines().joinToString("\n") { it.trimEnd() }

    public fun expandTabs(text: String, tabWidth: Int = 4): String {
        require(tabWidth >= 1) { "tabWidth must be >= 1" }
        val out = StringBuilder()
        var column = 0
        for (ch in text) {
            when (ch) {
                '\t' -> {
                    val spaces = tabWidth - (column % tabWidth)
                    repeat(spaces) { out.append(' ') }
                    column += spaces
                }
                '\n' -> {
                    out.append(ch)
                    column = 0
                }
                else -> {
                    out.append(ch)
                    column++
                }
            }
        }
        return out.toString()
    }

    private fun startsWith(bytes: ByteArray, vararg prefix: Int): Boolean {
        if (bytes.size < prefix.size) return false
        for (index in prefix.indices) {
            if ((bytes[index].toInt() and 0xFF) != prefix[index]) return false
        }
        return true
    }

    private fun List<Byte>.toByteArray(): ByteArray {
        val result = ByteArray(size)
        forEachIndexed { index, byte -> result[index] = byte }
        return result
    }
}
