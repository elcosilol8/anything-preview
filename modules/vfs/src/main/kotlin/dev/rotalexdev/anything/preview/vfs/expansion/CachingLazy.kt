package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.InMemoryVfs
import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VfsEvent
import dev.rotalexdev.anything.preview.vfs.VfsStat
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/*
 * Caching and lazy backends: a bounded LRU read cache with write-through
 * invalidation, and a lazy backend that materializes files on first read
 * from a loader (bundled templates, generated sources, remote fetch).
 */

/** Bounded least-recently-used cache with hit/miss accounting. */
public class LruCache<K, V>(
    public val maxEntries: Int,
    public val maxWeight: Long = Long.MAX_VALUE,
    private val weigher: (K, V) -> Long = { _, _ -> 1L },
) {
    private val entries = LinkedHashMap<K, V>(16, 0.75f, true)
    private var weight: Long = 0
    private var hits: Long = 0
    private var misses: Long = 0
    private var evictions: Long = 0

    init {
        require(maxEntries >= 1) { "maxEntries must be >= 1" }
    }

    public val size: Int get() = synchronized(this) { entries.size }

    public val currentWeight: Long get() = synchronized(this) { weight }

    public val hitCount: Long get() = synchronized(this) { hits }

    public val missCount: Long get() = synchronized(this) { misses }

    public val evictionCount: Long get() = synchronized(this) { evictions }

    public val hitRate: Double
        get() = synchronized(this) {
            val total = hits + misses
            if (total == 0L) 0.0 else hits.toDouble() / total.toDouble()
        }

    public fun get(key: K): V? = synchronized(this) {
        val value = entries[key]
        if (value == null) misses++ else hits++
        value
    }

    public fun peek(key: K): V? = synchronized(this) {
        // LinkedHashMap in access-order mode reorders on get; iterate to peek.
        entries.entries.firstOrNull { it.key == key }?.value
    }

    public fun put(key: K, value: V) {
        synchronized(this) {
            entries.remove(key)?.let { weight -= weigher(key, it) }
            entries[key] = value
            weight += weigher(key, value)
            evictLocked()
        }
    }

    public fun getOrPut(key: K, loader: () -> V?): V? {
        get(key)?.let { return it }
        val loaded = loader() ?: return null
        put(key, loaded)
        return loaded
    }

    public fun remove(key: K): V? = synchronized(this) {
        entries.remove(key)?.also { weight -= weigher(key, it) }
    }

    public fun removeMatching(predicate: (K) -> Boolean): Int = synchronized(this) {
        val victims = entries.keys.filter(predicate)
        victims.forEach { key ->
            entries.remove(key)?.let { weight -= weigher(key, it) }
        }
        victims.size
    }

    public fun keysOldestFirst(): List<K> = synchronized(this) { entries.keys.toList() }

    public fun clear() {
        synchronized(this) {
            entries.clear()
            weight = 0
        }
    }

    private fun evictLocked() {
        val iterator = entries.entries.iterator()
        while ((entries.size > maxEntries || weight > maxWeight) && iterator.hasNext()) {
            val eldest = iterator.next()
            weight -= weigher(eldest.key, eldest.value)
            iterator.remove()
            evictions++
        }
    }
}

/** Configuration for [CachingVfs]. */
public data class CacheConfig(
    public val maxEntries: Int = 512,
    public val maxBytes: Long = 16L * 1024 * 1024,
    public val cacheNegativeResults: Boolean = true,
    public val writeThrough: Boolean = true,
)

/**
 * Read-caching wrapper. Writes update the cache (write-through) or drop the
 * entry; deletes and moves invalidate; external changes arriving through
 * the delegate's event stream invalidate too, so the cache never serves
 * bytes the delegate no longer holds.
 */
public class CachingVfs(delegate: VirtualFileSystem, public val config: CacheConfig = CacheConfig()) :
    DelegatingVfs(delegate) {
    private val cache = LruCache<VPath, ByteArray>(
        maxEntries = config.maxEntries,
        maxWeight = config.maxBytes,
        weigher = { _, bytes -> bytes.size.toLong() },
    )
    private val negative = HashSet<VPath>()

    init {
        delegate.watch { event -> invalidateFor(event) }
    }

    public val cacheSize: Int get() = cache.size

    public val cachedBytes: Long get() = cache.currentWeight

    public val hitRate: Double get() = cache.hitRate

    public val hitCount: Long get() = cache.hitCount

    public val missCount: Long get() = cache.missCount

    override fun read(path: VPath): ByteArray? {
        cache.get(path)?.let { return it.copyOf() }
        synchronized(this) {
            if (config.cacheNegativeResults && path in negative) return null
        }
        val bytes = delegate.read(path)
        if (bytes == null) {
            if (config.cacheNegativeResults) synchronized(this) { negative.add(path) }
        } else {
            cache.put(path, bytes.copyOf())
        }
        return bytes
    }

    override fun write(path: VPath, bytes: ByteArray) {
        delegate.write(path, bytes)
        synchronized(this) { negative.remove(path) }
        if (config.writeThrough) {
            cache.put(path, bytes.copyOf())
        } else {
            cache.remove(path)
        }
    }

    override fun delete(path: VPath): Boolean {
        val deleted = delegate.delete(path)
        cache.removeMatching { it == path || PathAlgebra.isSelfOrAncestor(path, it) }
        synchronized(this) { negative.remove(path) }
        return deleted
    }

    override fun move(from: VPath, to: VPath) {
        delegate.move(from, to)
        cache.removeMatching {
            PathAlgebra.isSelfOrAncestor(from, it) || PathAlgebra.isSelfOrAncestor(to, it)
        }
        synchronized(this) {
            negative.remove(from)
            negative.remove(to)
        }
    }

    override fun exists(path: VPath): Boolean {
        if (cache.peek(path) != null) return true
        synchronized(this) {
            if (config.cacheNegativeResults && path in negative) return false
        }
        return delegate.exists(path)
    }

    /** Drops every cached entry; the next reads go to the delegate. */
    public fun flush() {
        cache.clear()
        synchronized(this) { negative.clear() }
    }

    /** Warms the cache for [paths]; returns how many files were cached. */
    public fun prefetch(paths: List<VPath>): Int {
        var loaded = 0
        for (path in paths) {
            if (read(path) != null) loaded++
        }
        return loaded
    }

    /** Warms the cache for every file under [root] matching [glob]. */
    public fun prefetchMatching(root: VPath, glob: ExtendedGlob): Int =
        prefetch(delegate.walk(root).map { it.path }.filter { glob.matches(it) })

    private fun invalidateFor(event: VfsEvent) {
        when (event) {
            is VfsEvent.Created, is VfsEvent.Modified -> {
                cache.remove(event.path)
                synchronized(this) { negative.remove(event.path) }
            }
            is VfsEvent.Deleted -> cache.remove(event.path)
            is VfsEvent.Moved -> {
                cache.removeMatching { PathAlgebra.isSelfOrAncestor(event.from, it) }
            }
        }
    }
}

/** Loader for [LazyVfs]: returns content for a path, or null when unknown. */
public fun interface LazyLoader {
    public fun load(path: VPath): ByteArray?
}

/**
 * Lazy backend over an in-memory store: [knownPaths] are advertised in
 * listings before they exist, and content materializes on first read via
 * [loader]. Writes materialize immediately; eviction drops content back to
 * the unloaded state without forgetting the path.
 */
public class LazyVfs(
    private val loader: LazyLoader,
    knownPaths: List<VPath> = emptyList(),
    private val backing: InMemoryVfs = InMemoryVfs(),
) : DelegatingVfs(backing) {
    private val known = LinkedHashSet<VPath>(knownPaths)
    private val loaded = HashSet<VPath>()
    private var loadCount: Long = 0
    private var loadFailures: Long = 0

    public val materializedCount: Int get() = synchronized(this) { loaded.size }

    public val knownCount: Int get() = synchronized(this) { known.size }

    public val totalLoads: Long get() = synchronized(this) { loadCount }

    public val totalLoadFailures: Long get() = synchronized(this) { loadFailures }

    public fun registerKnown(path: VPath) {
        synchronized(this) { known.add(path) }
    }

    public fun isMaterialized(path: VPath): Boolean = synchronized(this) { path in loaded } || backing.isFile(path)

    public fun isKnown(path: VPath): Boolean = synchronized(this) { path in known } || backing.exists(path)

    override fun exists(path: VPath): Boolean = isKnown(path)

    override fun read(path: VPath): ByteArray? {
        backing.read(path)?.let { return it }
        val shouldLoad = synchronized(this) { path in known && path !in loaded }
        if (!shouldLoad) return null
        val bytes = loader.load(path)
        synchronized(this) {
            loadCount++
            if (bytes == null) loadFailures++
        }
        if (bytes == null) return null
        backing.write(path, bytes)
        synchronized(this) { loaded.add(path) }
        return bytes
    }

    override fun write(path: VPath, bytes: ByteArray) {
        backing.write(path, bytes)
        synchronized(this) {
            known.add(path)
            loaded.add(path)
        }
    }

    override fun delete(path: VPath): Boolean {
        val wasKnown = synchronized(this) {
            val removed = known.remove(path)
            loaded.remove(path)
            removed
        }
        val deleted = backing.delete(path)
        return wasKnown || deleted
    }

    override fun list(path: VPath): List<VfsStat> {
        val merged = LinkedHashMap<VPath, VfsStat>()
        for (stat in backing.list(path)) merged[stat.path] = stat
        synchronized(this) {
            for (candidate in known) {
                if (candidate.parent == path && candidate !in merged) {
                    merged[candidate] = VfsStat(
                        candidate,
                        dev.rotalexdev.anything.preview.vfs.VfsNodeKind.FILE,
                        -1,
                        0,
                    )
                }
            }
        }
        return merged.values.sortedBy { it.path.name }
    }

    override fun walk(root: VPath): List<VfsStat> {
        val merged = LinkedHashMap<VPath, VfsStat>()
        for (stat in backing.walk(root)) merged[stat.path] = stat
        synchronized(this) {
            for (candidate in known) {
                if (PathAlgebra.isSelfOrAncestor(root, candidate) && candidate !in merged) {
                    merged[candidate] = VfsStat(
                        candidate,
                        dev.rotalexdev.anything.preview.vfs.VfsNodeKind.FILE,
                        -1,
                        0,
                    )
                }
            }
        }
        return merged.values.sortedBy { it.path.value }
    }

    /** Materializes every known path under [root]; returns successes. */
    public fun materializeAll(root: VPath = VPath.ROOT): Int {
        val targets = synchronized(this) {
            known.filter { PathAlgebra.isSelfOrAncestor(root, it) }
        }
        return targets.count { read(it) != null }
    }

    /** Drops materialized content for [path]; it stays known and reloadable. */
    public fun evict(path: VPath): Boolean {
        val wasLoaded = synchronized(this) { loaded.remove(path) }
        if (wasLoaded) backing.delete(path)
        return wasLoaded
    }

    /** Evicts least-recently materialized files until at most [maxLoaded] remain. */
    public fun evictDownTo(maxLoaded: Int): Int {
        val victims = synchronized(this) {
            val excess = loaded.size - maxLoaded
            if (excess <= 0) emptyList() else loaded.take(excess)
        }
        return victims.count { evict(it) }
    }
}
