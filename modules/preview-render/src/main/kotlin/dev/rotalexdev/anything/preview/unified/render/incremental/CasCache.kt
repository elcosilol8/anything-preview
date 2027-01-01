package dev.rotalexdev.anything.preview.unified.render.incremental

import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.ir.diff.CanonicalWriter
import dev.rotalexdev.anything.preview.unified.ir.diff.SubtreeHash
import dev.rotalexdev.anything.preview.unified.ir.diff.propValue
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Content-addressed cache (9A): a render is keyed by the hash of
 * everything that determines it — source text plus full render config —
 * never by file name or timestamp. Same key therefore always means same
 * pixels; there is no invalidation protocol to get wrong, only eviction.
 *
 * Two layers:
 * - [CasCache]: bounded in-memory LRU with weight accounting and stats.
 * - [BlobCas]: optional on-disk byte store; reads re-verify the hash, so
 *   a corrupted or tampered entry is a miss, never a wrong render.
 */

/** Content address: SHA-256 hex of a canonical key encoding. */
@JvmInline
public value class ContentAddress(public val hex: String) {
    init {
        require(hex.length == 64 && hex.all { it in '0'..'9' || it in 'a'..'f' }) {
            "ContentAddress must be 64 lowercase hex chars"
        }
    }

    override fun toString(): String = hex.take(12)

    public companion object {
        public fun of(bytes: ByteArray): ContentAddress =
            ContentAddress(SubtreeHash.sha256(bytes).hex)

        public fun of(text: String): ContentAddress = of(text.toByteArray(Charsets.UTF_8))
    }
}

/**
 * Everything that determines one preview render, in one value. Any field
 * change is a different address; [rendererVersion] is bumped by hand when
 * layout/paint semantics change so stale disk entries age out by key,
 * not by hope.
 */
public data class RenderConfigKey(
    public val frontendId: String,
    public val source: String,
    public val viewport: Viewport,
    public val mode: RenderMode,
    public val themeName: String? = null,
    public val inputs: Map<String, PropValue> = emptyMap(),
    public val rendererVersion: Int = CURRENT_RENDERER_VERSION,
) {
    init {
        require(frontendId.isNotBlank()) { "frontendId must not be blank" }
        require(rendererVersion >= 0) { "rendererVersion must be >= 0" }
    }

    /** Canonical encoding; the source enters by hash, never in clear in logs. */
    public fun canonical(): String {
        val writer = CanonicalWriter()
        writer.open("render-config")
        writer.field("version", rendererVersion)
        writer.field("frontend", frontendId)
        writer.field("sourceHash", ContentAddress.of(source).hex)
        writer.field("sourceLength", source.length)
        writer.field("widthDp", viewport.widthDp)
        writer.field("heightDp", viewport.heightDp)
        writer.field("density", viewport.density)
        writer.field("fontScale", viewport.fontScale)
        writer.field("mode", mode.name)
        writer.field("theme", themeName)
        writer.open("inputs")
        for ((key, value) in inputs.toSortedMap()) {
            writer.field("k", key)
            writer.propValue(value)
        }
        writer.close()
        writer.close()
        return writer.build()
    }

    public fun address(): ContentAddress = ContentAddress.of(canonical())

    /** Same render in the other mode: a different address, by construction. */
    public fun withMode(mode: RenderMode): RenderConfigKey = copy(mode = mode)

    public companion object {
        /** Bump when layout/paint output changes for identical input. */
        public const val CURRENT_RENDERER_VERSION: Int = 1
    }
}

public class CasStats(
    public val hits: Long,
    public val misses: Long,
    public val puts: Long,
    public val evictions: Long,
    public val entries: Int,
    public val totalWeight: Long,
) {
    public val hitRate: Double
        get() = if (hits + misses == 0L) 0.0 else hits.toDouble() / (hits + misses)

    override fun toString(): String =
        "cas hits=$hits misses=$misses hitRate=${"%.3f".format(hitRate)} " +
            "puts=$puts evictions=$evictions entries=$entries weight=$totalWeight"
}

/**
 * Bounded LRU keyed by [ContentAddress]. Eviction is by entry count and
 * by total [weigher] weight, whichever binds first; a single value
 * heavier than [maxWeight] is never stored (counted as an eviction of
 * itself) so one huge render cannot flush the whole cache.
 *
 * Thread-safe: all operations synchronize on the cache. Values must be
 * immutable (display lists and placed trees are).
 */
public class CasCache<V>(
    public val maxEntries: Int = 128,
    public val maxWeight: Long = 64L * 1024 * 1024,
    private val weigher: (V) -> Long = { 1L },
) {
    init {
        require(maxEntries > 0) { "maxEntries must be > 0" }
        require(maxWeight > 0) { "maxWeight must be > 0" }
    }

    private class Entry<V>(val value: V, val weight: Long)

    private val map = LinkedHashMap<ContentAddress, Entry<V>>(16, 0.75f, true)
    private var totalWeight = 0L
    private var hits = 0L
    private var misses = 0L
    private var puts = 0L
    private var evictions = 0L

    @Synchronized
    public fun get(address: ContentAddress): V? {
        val entry = map[address]
        if (entry == null) {
            misses++
            return null
        }
        hits++
        return entry.value
    }

    /** Lookup without touching stats or recency; for diagnostics/tests. */
    @Synchronized
    public fun peek(address: ContentAddress): V? =
        map.entries.firstOrNull { it.key == address }?.value?.value

    @Synchronized
    public fun put(address: ContentAddress, value: V) {
        puts++
        val weight = weigher(value).coerceAtLeast(0L)
        map.remove(address)?.let { totalWeight -= it.weight }
        if (weight > maxWeight) {
            evictions++
            return
        }
        map[address] = Entry(value, weight)
        totalWeight += weight
        evictUntilWithinBounds(protect = address)
    }

    /** Returns the stored value, computing and storing it on a miss. */
    public fun getOrPut(address: ContentAddress, compute: () -> V): V {
        get(address)?.let { return it }
        val value = compute()
        put(address, value)
        return value
    }

    @Synchronized
    public fun remove(address: ContentAddress): Boolean {
        val removed = map.remove(address) ?: return false
        totalWeight -= removed.weight
        return true
    }

    @Synchronized
    public fun clear() {
        map.clear()
        totalWeight = 0L
    }

    @Synchronized
    public fun stats(): CasStats =
        CasStats(hits, misses, puts, evictions, map.size, totalWeight)

    private fun evictUntilWithinBounds(protect: ContentAddress) {
        val iterator = map.entries.iterator()
        while ((map.size > maxEntries || totalWeight > maxWeight) && iterator.hasNext()) {
            val eldest = iterator.next()
            if (eldest.key == protect && map.size == 1) break
            if (eldest.key == protect) continue
            iterator.remove()
            totalWeight -= eldest.value.weight
            evictions++
        }
    }
}

/**
 * On-disk content-addressed byte store: `<dir>/<first2>/<full hex>`.
 * Writes go to a temp file in the same directory and rename atomically,
 * so a crash mid-write leaves at most an orphan temp file, never a
 * truncated entry under a valid address. Reads verify the digest.
 */
public class BlobCas(public val directory: File) {
    init {
        directory.mkdirs()
        require(directory.isDirectory) { "BlobCas directory not usable: $directory" }
    }

    private fun fileFor(address: ContentAddress): File =
        File(File(directory, address.hex.take(2)), address.hex)

    /** Stores [bytes] under their own address; returns that address. */
    public fun put(bytes: ByteArray): ContentAddress {
        val address = ContentAddress.of(bytes)
        put(address, bytes)
        return address
    }

    /**
     * Stores [bytes] under [address] after verifying they hash to it:
     * writing bytes under a foreign address is refused, always.
     */
    public fun put(address: ContentAddress, bytes: ByteArray) {
        require(ContentAddress.of(bytes) == address) {
            "bytes do not hash to $address; refusing to store under a foreign address"
        }
        val target = fileFor(address)
        if (target.isFile && target.length() == bytes.size.toLong()) return
        target.parentFile.mkdirs()
        val temp = File.createTempFile("cas-", ".tmp", target.parentFile)
        try {
            temp.writeBytes(bytes)
            Files.move(
                temp.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    /** Bytes for [address], or null when absent or corrupted (hash mismatch). */
    public fun get(address: ContentAddress): ByteArray? {
        val file = fileFor(address)
        if (!file.isFile) return null
        val bytes = file.readBytes()
        if (ContentAddress.of(bytes) != address) {
            file.delete()
            return null
        }
        return bytes
    }

    public fun contains(address: ContentAddress): Boolean = fileFor(address).isFile

    public fun remove(address: ContentAddress): Boolean = fileFor(address).delete()

    /** Number of stored blobs (temp files excluded). */
    public fun size(): Int =
        directory.walkTopDown().count { it.isFile && it.name.length == 64 }
}
