package dev.rotalexdev.anything.preview.engine.paint

/*
 * Display-list node cache: unchanged subtrees (same structural hash) are
 * not re-rasterized. Keys are the FNV structural hash of the op list plus
 * viewport; values are rendered tiles. LRU eviction under a byte budget.
 * Not thread-safe by design (confine to one thread, like the rest of the
 * engine); the matrix runner gives each cell its own cache.
 */
public data class NodeCacheStats(
    public val hits: Long,
    public val misses: Long,
    public val evictions: Long,
    public val entries: Int,
    public val bytes: Long,
) {
    public val hitRate: Float
        get() = if (hits + misses == 0L) 0f else hits.toFloat() / (hits + misses)
}

public class NodeCache(
    public val maxBytes: Long = 32L * 1024 * 1024,
    private val rasterizer: Rasterizer = Rasterizer(),
) {
    init {
        require(maxBytes > 0) { "maxBytes must be > 0" }
    }

    private class Entry(val tile: ArgbBuffer) {
        val bytes: Long get() = tile.byteSize
    }

    // Access-ordered LinkedHashMap is the LRU structure.
    private val entries = LinkedHashMap<Long, Entry>(64, 0.75f, true)
    private var currentBytes = 0L
    private var hits = 0L
    private var misses = 0L
    private var evictions = 0L

    /** Cache key for an op list rendered into [viewport]. */
    public fun keyFor(ops: List<DrawOp>, viewport: Size): Long {
        var hash = 1469598103934665603L
        hash = (hash xor viewport.width.toBits().toLong()) * 1099511628211L
        hash = (hash xor viewport.height.toBits().toLong()) * 1099511628211L
        for (op in ops) {
            hash = (hash xor opHash(op)) * 1099511628211L
        }
        return hash
    }

    /**
     * Returns the rendered tile for [ops], rendering and caching on a
     * miss. The returned buffer is a copy: callers may composite or mutate
     * it without poisoning the cache.
     */
    public fun render(ops: List<DrawOp>, viewport: Size): ArgbBuffer {
        val key = keyFor(ops, viewport)
        entries[key]?.let { entry ->
            hits++
            return entry.tile.copy()
        }
        misses++
        val tile = rasterizer.renderOps(ops, viewport)
        store(key, tile)
        return tile.copy()
    }

    /** Renders a whole list through the cache (whole-frame reuse). */
    public fun render(list: DisplayList): ArgbBuffer {
        val key = list.structuralHash()
        entries[key]?.let { entry ->
            hits++
            return entry.tile.copy()
        }
        misses++
        val tile = rasterizer.render(list)
        store(key, tile)
        return tile.copy()
    }

    private fun store(key: Long, tile: ArgbBuffer) {
        if (tile.byteSize > maxBytes) return
        entries.remove(key)?.let { currentBytes -= it.bytes }
        entries[key] = Entry(tile)
        currentBytes += tile.byteSize
        val iterator = entries.entries.iterator()
        while (currentBytes > maxBytes && iterator.hasNext()) {
            val eldest = iterator.next()
            if (eldest.key == key) break
            iterator.remove()
            currentBytes -= eldest.value.bytes
            evictions++
        }
    }

    public fun invalidate(key: Long): Boolean {
        val removed = entries.remove(key) ?: return false
        currentBytes -= removed.bytes
        return true
    }

    public fun clear() {
        entries.clear()
        currentBytes = 0
    }

    public fun stats(): NodeCacheStats = NodeCacheStats(
        hits = hits,
        misses = misses,
        evictions = evictions,
        entries = entries.size,
        bytes = currentBytes,
    )
}
