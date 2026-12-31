package dev.rota.preview.engine.perf

import java.security.MessageDigest

/*
 * Content-addressed cache (proposal 15): key = SHA-256(source + config),
 * so identical inputs always hit and any edit misses exactly once.
 * Byte-budgeted LRU over rendered artifacts (PNG bytes, buffers encoded
 * by the caller). In-memory; persistence is the host's job via
 * export/import of entries.
 */
public object ContentHash {
    /** SHA-256 hex of [parts] joined with length prefixes (no ambiguity). */
    public fun sha256(vararg parts: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        for (part in parts) {
            val bytes = part.toByteArray(Charsets.UTF_8)
            digest.update(bytes.size.toString().toByteArray(Charsets.US_ASCII))
            digest.update(0)
            digest.update(bytes)
            digest.update(0)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    public fun sha256Bytes(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(bytes).joinToString("") { "%02x".format(it) }
    }

    /** Cache key for a source rendered under a config hash. */
    public fun keyFor(source: String, configHash: Long): String =
        sha256(source, configHash.toString())
}

public data class CasStats(
    public val hits: Long,
    public val misses: Long,
    public val evictions: Long,
    public val entries: Int,
    public val bytes: Long,
    public val maxBytes: Long,
) {
    public val hitRate: Float
        get() = if (hits + misses == 0L) 0f else hits.toFloat() / (hits + misses)

    public fun render(): String =
        "cas entries=$entries bytes=$bytes/$maxBytes hits=$hits misses=$misses " +
            "hitRate=${(hitRate * 100).toInt()}% evictions=$evictions"
}

public class CasCache(public val maxBytes: Long = 64L * 1024 * 1024) {
    init {
        require(maxBytes > 0) { "maxBytes must be > 0" }
    }

    private val entries = LinkedHashMap<String, ByteArray>(64, 0.75f, true)
    private var currentBytes = 0L
    private var hits = 0L
    private var misses = 0L
    private var evictions = 0L

    public fun get(key: String): ByteArray? {
        val value = entries[key]
        if (value == null) {
            misses++
            return null
        }
        hits++
        return value.copyOf()
    }

    /** Stores [value]; returns false when it alone exceeds the budget. */
    public fun put(key: String, value: ByteArray): Boolean {
        if (value.size > maxBytes) return false
        entries.remove(key)?.let { currentBytes -= it.size }
        entries[key] = value.copyOf()
        currentBytes += value.size
        val iterator = entries.entries.iterator()
        while (currentBytes > maxBytes && iterator.hasNext()) {
            val eldest = iterator.next()
            if (eldest.key == key) break
            iterator.remove()
            currentBytes -= eldest.value.size
            evictions++
        }
        return true
    }

    /** Get-or-compute: the only path most callers need. */
    public fun getOrCompute(key: String, compute: () -> ByteArray): ByteArray {
        get(key)?.let { return it }
        val computed = compute()
        put(key, computed)
        return computed
    }

    public fun contains(key: String): Boolean = key in entries

    public fun remove(key: String): Boolean {
        val removed = entries.remove(key) ?: return false
        currentBytes -= removed.size
        return true
    }

    public fun clear() {
        entries.clear()
        currentBytes = 0
    }

    public fun keys(): List<String> = entries.keys.toList()

    public fun stats(): CasStats = CasStats(
        hits = hits,
        misses = misses,
        evictions = evictions,
        entries = entries.size,
        bytes = currentBytes,
        maxBytes = maxBytes,
    )

    /** Snapshot for persistence: key -> bytes (copies). */
    public fun exportEntries(): Map<String, ByteArray> =
        entries.mapValues { it.value.copyOf() }

    public fun importEntries(snapshot: Map<String, ByteArray>) {
        for ((key, value) in snapshot) put(key, value)
    }
}
