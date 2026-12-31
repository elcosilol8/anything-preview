package dev.rotalexdev.anything.preview.unified.spi

import dev.rotalexdev.anything.preview.unified.ir.Diagnostic
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult

/**
 * Immutable registry of the frontends a host offers: the single place that
 * knows which [FrontendId]s and file extensions exist. Hosts look frontends
 * up here instead of switching over a closed enum, so adding a frontend is
 * one registration line at the composition root.
 *
 * Duplicate ids are a programming error and fail construction. Duplicate
 * file extensions are allowed (two engines may both read `.xml`);
 * [byExtension] returns the first registered claimant and
 * [allByExtension] returns every claimant in registration order.
 */
public class FrontendRegistry(frontends: Collection<PreviewFrontend>) {
    private val byId: Map<FrontendId, PreviewFrontend>
    private val ordered: List<PreviewFrontend> = frontends.toList()

    init {
        val map = LinkedHashMap<FrontendId, PreviewFrontend>()
        for (frontend in ordered) {
            require(frontend.id !in map) { "duplicate frontend id '${frontend.id}' in registry" }
            map[frontend.id] = frontend
        }
        byId = map
    }

    public val size: Int get() = ordered.size
    public val isEmpty: Boolean get() = ordered.isEmpty()

    /** All registered frontends, in registration order. */
    public val all: List<PreviewFrontend> get() = ordered

    /** All registered ids, in registration order. */
    public val ids: List<FrontendId> get() = ordered.map { it.id }

    public operator fun contains(id: FrontendId): Boolean = id in byId

    /** The frontend with [id], or null when not registered. */
    public operator fun get(id: FrontendId): PreviewFrontend? = byId[id]

    /** The frontend with [id]; throws with the registered ids when absent. */
    public fun require(id: FrontendId): PreviewFrontend = byId[id] ?: throw NoSuchElementException(
        "no frontend registered with id '$id' (registered: ${ids.joinToString()})",
    )

    /**
     * First frontend claiming [extension] (with or without the dot, any
     * case), or null. Registration order is the priority order.
     */
    public fun byExtension(extension: String): PreviewFrontend? = allByExtension(extension).firstOrNull()

    /** Every frontend claiming [extension], in registration order. */
    public fun allByExtension(extension: String): List<PreviewFrontend> {
        val normalized = normalizeExtension(extension)
        if (normalized.isEmpty()) return emptyList()
        return ordered.filter { frontend ->
            frontend.fileExtensions.any { normalizeExtension(it) == normalized }
        }
    }

    /**
     * Routes [fileName] by its extension, e.g. `MainActivity.kt` to the
     * frontend claiming `kt`. Null when the name has no usable extension.
     */
    public fun byFileName(fileName: String): PreviewFrontend? {
        val dot = fileName.lastIndexOf('.')
        if (dot <= 0 || dot == fileName.length - 1) return null
        return byExtension(fileName.substring(dot + 1))
    }

    /**
     * One-shot evaluation by id. An unregistered id is a
     * [PreviewResult.Failure] (`spi.unknown-frontend`), not an exception:
     * ids often come from user settings or file routing, where a graceful
     * diagnostic beats a crash.
     */
    public fun evaluate(id: FrontendId, request: PreviewRequest): PreviewResult {
        val frontend = byId[id] ?: return PreviewResult.Failure(
            listOf(
                Diagnostic.error(
                    code = "spi.unknown-frontend",
                    message = "no frontend registered with id '$id' (registered: ${ids.joinToString()})",
                    frontendId = id.value,
                ),
            ),
        )
        return frontend.evaluateOnce(request)
    }

    /** Mutable accumulator for [FrontendRegistry]; build then discard. */
    public class Builder {
        private val frontends: MutableList<PreviewFrontend> = mutableListOf()

        public fun register(frontend: PreviewFrontend): Builder = apply { frontends += frontend }

        public fun registerAll(frontends: Iterable<PreviewFrontend>): Builder = apply {
            this.frontends += frontends
        }

        public fun build(): FrontendRegistry = FrontendRegistry(frontends)
    }

    public companion object {
        public val EMPTY: FrontendRegistry = FrontendRegistry(emptyList())

        public fun of(vararg frontends: PreviewFrontend): FrontendRegistry = FrontendRegistry(frontends.asList())

        public fun builder(): Builder = Builder()
    }
}

private fun normalizeExtension(extension: String): String = extension.trim().removePrefix(".").lowercase()

/**
 * Registry DSL, the composition-root spelling:
 *
 * ```
 * val registry = frontends {
 *     register(XmlFrontend)
 *     register(ComposeFrontend)
 * }
 * ```
 */
public fun frontends(block: FrontendRegistry.Builder.() -> Unit): FrontendRegistry =
    FrontendRegistry.builder().apply(block).build()
