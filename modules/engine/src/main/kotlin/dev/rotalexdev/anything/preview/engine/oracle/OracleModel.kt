package dev.rotalexdev.anything.preview.engine.oracle

import dev.rotalexdev.anything.preview.engine.coverage.FidelityLevel

/**
 * Differential-oracle framework (proposal 2).
 *
 * The subject (our interpreters) and an oracle (a renderer treated as truth)
 * both render the same [RenderRequest] into a [RenderedFrame]: a bounds tree
 * (L1), an ARGB pixel buffer (L2), a semantics tree (L5), and diagnostics
 * (L0). The runner compares them and emits coverage evidence.
 *
 * Honest limit, stated here and in docs/engine-ola-a.md: this module ships
 * the framework plus a *self-reference* renderer built on the repo's own
 * interpreters. Paparazzi (LayoutLib) and Roborazzi (Robolectric Native
 * Graphics) are **not** dependencies of this module — adding them is a build
 * decision for the coordinator — so [PaparazziOracleAdapter] /
 * [RoborazziOracleAdapter] define the exact contract and report themselves
 * unavailable instead of pretending to render. Evidence produced against the
 * self-reference oracle proves determinism/regression-freedom, never
 * fidelity against Android; the oracleId in every evidence record says which
 * one produced it, so the two can never be confused in a report.
 */
public enum class SourceKind { XML, COMPOSE }

public data class RenderRequest(
    public val kind: SourceKind,
    public val source: String,
    /** Corpus case / test identifier carried into evidence. */
    public val caseId: String,
    public val viewportWidthPx: Int = DEFAULT_WIDTH_PX,
    public val viewportHeightPx: Int = DEFAULT_HEIGHT_PX,
    public val density: Double = 2.0,
    public val fontScale: Double = 1.0,
    public val darkTheme: Boolean = false,
    /** Virtual time for L4 seek(t); static renders use 0. */
    public val timeMs: Long = 0,
) {
    init {
        require(viewportWidthPx > 0 && viewportHeightPx > 0) { "viewport must be positive" }
        require(density > 0.0) { "density must be positive" }
        require(caseId.isNotBlank()) { "caseId must not be blank: evidence needs a name" }
    }

    public val widthDp: Double get() = viewportWidthPx / density
    public val heightDp: Double get() = viewportHeightPx / density

    public companion object {
        public const val DEFAULT_WIDTH_PX: Int = 720
        public const val DEFAULT_HEIGHT_PX: Int = 1280
    }
}

/** Integer pixel rectangle; the L1 comparison unit (±1 px per edge). */
public data class IntRect(public val left: Int, public val top: Int, public val right: Int, public val bottom: Int) {
    public val width: Int get() = right - left
    public val height: Int get() = bottom - top
    public val area: Long get() = width.toLong() * height.toLong()
    public val isEmpty: Boolean get() = width <= 0 || height <= 0

    public fun intersection(other: IntRect): IntRect = IntRect(
        maxOf(left, other.left),
        maxOf(top, other.top),
        minOf(right, other.right),
        minOf(bottom, other.bottom),
    )

    /** Intersection-over-union; 1.0 for identical rects, 0.0 for disjoint. */
    public fun iou(other: IntRect): Double {
        val inter = intersection(other).area.coerceAtLeast(0)
        val union = area + other.area - inter
        return if (union <= 0L) 1.0 else inter.toDouble() / union.toDouble()
    }

    /** Largest absolute edge delta; the L1 criterion compares this to 1. */
    public fun maxEdgeDelta(other: IntRect): Int = maxOf(
        kotlin.math.abs(left - other.left),
        kotlin.math.abs(top - other.top),
        kotlin.math.abs(right - other.right),
        kotlin.math.abs(bottom - other.bottom),
    )

    override fun toString(): String = "[$left,$top ${width}x$height]"
}

/** One laid-out node: tree path identity plus kind/id for matching. */
public data class NodeBounds(
    /** Stable tree path, e.g. `0/2/1`; primary match key. */
    public val path: String,
    public val kind: String,
    public val id: String?,
    public val rect: IntRect,
    public val children: List<NodeBounds> = emptyList(),
) {
    public fun walk(): Sequence<NodeBounds> = sequence {
        yield(this@NodeBounds)
        for (child in children) yieldAll(child.walk())
    }

    public fun flatten(): List<NodeBounds> = walk().toList()
}

/** One semantics/accessibility node (L5 comparison unit). */
public data class SemanticNode(
    public val role: String,
    public val label: String? = null,
    public val state: Map<String, String> = emptyMap(),
    public val actions: Set<String> = emptySet(),
    public val bounds: IntRect? = null,
    public val children: List<SemanticNode> = emptyList(),
) {
    public fun walk(): Sequence<SemanticNode> = sequence {
        yield(this@SemanticNode)
        for (child in children) yieldAll(child.walk())
    }
}

/** What a renderer produced for one request. Any part may be absent. */
public data class RenderedFrame(
    public val rendererId: String,
    public val bounds: NodeBounds?,
    public val pixels: ArgbBuffer?,
    public val semantics: SemanticNode?,
    public val diagnostics: List<String> = emptyList(),
    /** False when parsing/evaluation failed (L0 failure). */
    public val succeeded: Boolean = bounds != null,
) {
    public companion object {
        public fun failure(rendererId: String, diagnostics: List<String>): RenderedFrame =
            RenderedFrame(rendererId, null, null, null, diagnostics, succeeded = false)
    }
}

/**
 * A renderer that can act as subject or oracle. Implementations must be
 * deterministic for a given request (same input, byte-identical frame):
 * the differential runner's regression value depends on it.
 */
public interface OracleRenderer {
    public val rendererId: String

    /** Levels this renderer can actually produce evidence for. */
    public val supportedLevels: Set<FidelityLevel>

    public fun render(request: RenderRequest): RenderedFrame
}

/** Thrown by adapters whose external engine is not on the classpath. */
public class OracleUnavailableException(public val oracleId: String, reason: String) :
    IllegalStateException("oracle '$oracleId' unavailable: $reason")
