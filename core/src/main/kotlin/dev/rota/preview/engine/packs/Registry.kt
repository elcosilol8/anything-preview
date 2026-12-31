package dev.rota.preview.engine.packs

/*
 * Pack registry: several versions of a pack can coexist; resolution picks
 * the highest version inside the requested range. Component lookup can be
 * scoped to a pack or global (with ambiguity reported, never guessed).
 */
public class PackRegistry {
    private val packs = mutableListOf<Pack>()

    public fun register(pack: Pack): PackRegistry {
        require(packs.none { it.id == pack.id && it.version == pack.version }) {
            "pack ${pack.id} ${pack.version} already registered"
        }
        packs += pack
        return this
    }

    public fun registerAll(toRegister: Iterable<Pack>): PackRegistry {
        toRegister.forEach { register(it) }
        return this
    }

    public fun packIds(): List<String> = packs.map { it.id }.distinct().sorted()

    public fun versionsOf(packId: String): List<SemVer> =
        packs.filter { it.id == packId }.map { it.version }.sorted()

    /** Highest registered version of [packId] inside [range], or null. */
    public fun resolvePack(packId: String, range: VersionRange = VersionRange.AnyVersion): Pack? =
        packs.filter { it.id == packId && range.contains(it.version) }
            .maxByOrNull { it.version }

    public sealed interface Resolution {
        public data class Found(
            public val pack: Pack,
            public val component: ComponentSpec,
        ) : Resolution

        public data class NotFound(public val componentName: String) : Resolution

        public data class Ambiguous(
            public val componentName: String,
            public val packIds: List<String>,
        ) : Resolution
    }

    /** Resolves [componentName] inside one pack at a version range. */
    public fun resolve(
        packId: String,
        componentName: String,
        range: VersionRange = VersionRange.AnyVersion,
    ): Resolution {
        val pack = resolvePack(packId, range) ?: return Resolution.NotFound(componentName)
        val component = pack.component(componentName) ?: return Resolution.NotFound(componentName)
        return Resolution.Found(pack, component)
    }

    /** Global lookup across latest pack versions; ambiguity is explicit. */
    public fun resolveGlobal(componentName: String): Resolution {
        val found = packIds().mapNotNull { packId ->
            val pack = resolvePack(packId) ?: return@mapNotNull null
            pack.component(componentName)?.let { pack to it }
        }
        return when (found.size) {
            0 -> Resolution.NotFound(componentName)
            1 -> Resolution.Found(found[0].first, found[0].second)
            else -> Resolution.Ambiguous(componentName, found.map { it.first.id })
        }
    }

    /** Aggregate coverage across latest versions, weighted by components. */
    public fun coverageAt(level: FidelityLevel): Float {
        val latest = packIds().mapNotNull { resolvePack(it) }
        val total = latest.sumOf { it.components.size }
        if (total == 0) return 0f
        val covered = latest.sumOf { pack -> pack.components.count { it.coverage.covers(level) } }
        return covered.toFloat() / total
    }

    public fun coverageReport(): String {
        val out = StringBuilder()
        out.appendLine("packs: ${packIds().joinToString(", ")}")
        for (packId in packIds()) {
            resolvePack(packId)?.let { out.appendLine(it.coverageReport()) }
        }
        out.appendLine("aggregate (latest versions, component-weighted):")
        for (level in FidelityLevel.entries) {
            out.appendLine("  ${level.name}: ${(coverageAt(level) * 100).toInt()}%")
        }
        return out.toString().trimEnd()
    }

    public companion object {
        /** Registry preloaded with every built-in pack. */
        public fun withBuiltins(): PackRegistry = PackRegistry().registerAll(BuiltinPacks.all())
    }
}
