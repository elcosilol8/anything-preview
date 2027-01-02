package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.GlyphAdvances
import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import kotlin.math.max

/*
 * Layout over the unified IR: constraints down, sizes up, offsets down —
 * the same single-pass protocol Compose and Android measure use, expressed
 * as registrable [LayoutStrategy]s instead of a `when` over node classes.
 *
 * [LayoutEngine] owns the cross-cutting rules every node obeys (style
 * width/height spec, padding) and delegates child arrangement to the
 * strategy registered for the node's kind (or its `layout` prop). A new
 * container kind is a registration, not an edit to this file:
 *
 * ```
 * val layouts = layoutStrategies {
 *     includeDefaults()
 *     mapKind(NodeKind("acme.masonry"), "grid")
 *     strategy("acme.masonry") { node, constraints, scope -> ... }
 * }
 * val placed = LayoutEngine(layouts).layout(root, viewport)
 * ```
 */

/**
 * Size constraints in dp. A max of [Double.POSITIVE_INFINITY] means
 * unbounded on that axis (scrollable content, intrinsic measurement).
 */
public data class Constraints(
    public val minWidth: Double = 0.0,
    public val maxWidth: Double = Double.POSITIVE_INFINITY,
    public val minHeight: Double = 0.0,
    public val maxHeight: Double = Double.POSITIVE_INFINITY,
) {
    init {
        require(minWidth >= 0.0 && minHeight >= 0.0) { "constraint minimums must be >= 0" }
        require(maxWidth >= minWidth) { "maxWidth ($maxWidth) < minWidth ($minWidth)" }
        require(maxHeight >= minHeight) { "maxHeight ($maxHeight) < minHeight ($minHeight)" }
    }

    public val hasBoundedWidth: Boolean get() = maxWidth.isFinite()
    public val hasBoundedHeight: Boolean get() = maxHeight.isFinite()
    public val hasTightWidth: Boolean get() = minWidth == maxWidth
    public val hasTightHeight: Boolean get() = minHeight == maxHeight

    /** Clamps [size] into these constraints. */
    public fun constrain(size: Size): Size = Size(
        width = size.width.coerceIn(minWidth, maxWidth),
        height = size.height.coerceIn(minHeight, maxHeight),
    )

    public fun constrainWidth(width: Double): Double = width.coerceIn(minWidth, maxWidth)

    public fun constrainHeight(height: Double): Double = height.coerceIn(minHeight, maxHeight)

    /** Same maximums, zero minimums: "at most this big". */
    public fun loosen(): Constraints = copy(minWidth = 0.0, minHeight = 0.0)

    /** Constraints shrunk by [insets] (padding): content gets what remains. */
    public fun deflate(insets: Insets): Constraints {
        val horizontal = insets.horizontal
        val vertical = insets.vertical
        return Constraints(
            minWidth = max(0.0, minWidth - horizontal),
            maxWidth = if (hasBoundedWidth) max(0.0, maxWidth - horizontal) else maxWidth,
            minHeight = max(0.0, minHeight - vertical),
            maxHeight = if (hasBoundedHeight) max(0.0, maxHeight - vertical) else maxHeight,
        )
    }

    public companion object {
        /** Exactly [size]. */
        public fun tight(size: Size): Constraints = Constraints(size.width, size.width, size.height, size.height)

        /** At most [size]. */
        public fun loose(size: Size): Constraints = Constraints(maxWidth = size.width, maxHeight = size.height)
    }
}

/** A measured node: its [size] and its children placed relative to its top-left. */
public class MeasuredNode(
    public val node: UiNode,
    public val size: Size,
    public val children: List<PlacedChild> = emptyList(),
) {
    /**
     * True once an out-of-flow box has been measured and placed against
     * its containing block (see ContainingBlock.kt). Strategies append
     * out-of-flow children as unresolved placeholders; the engine flips
     * this when it resolves them, so a higher ancestor never re-places
     * a box whose containing block was a nearer ancestor (positioned,
     * transformed, or flagged `formsContainingBlock`).
     */
    internal var containingBlockResolved: Boolean = false

    /** Resolves this subtree to absolute [PlacedNode]s with [origin] as top-left. */
    public fun placeAt(origin: Point): PlacedNode = PlacedNode(
        node = node,
        bounds = Bounds(origin.x, origin.y, size.width, size.height),
        children = children.map { it.measured.placeAt(origin + it.offset) },
    )
}

/** A measured child plus its offset inside the parent. */
public data class PlacedChild(public val offset: Point, public val measured: MeasuredNode)

/** A node with absolute [bounds] in viewport coordinates. */
public class PlacedNode(
    public val node: UiNode,
    public val bounds: Bounds,
    public val children: List<PlacedNode> = emptyList(),
) {
    /** Pre-order traversal of this subtree, starting with this node. */
    public fun walk(): Sequence<PlacedNode> = sequence {
        yield(this@PlacedNode)
        for (child in children) yieldAll(child.walk())
    }

    /** Bounds by node id for every node that declared one (first wins on duplicates). */
    public fun boundsById(): Map<String, Bounds> {
        val result = LinkedHashMap<String, Bounds>()
        for (placed in walk()) {
            val id = placed.node.id ?: continue
            if (id !in result) result[id] = placed.bounds
        }
        return result
    }

    public fun findById(id: String): PlacedNode? = walk().firstOrNull { it.node.id == id }
}

/**
 * One axis of a CSS `subgrid` inheritance: the parent grid's already
 * sized tracks over the range the subgrid item spans, in dp, plus the
 * parent's effective gap on that axis and the parent's named lines in
 * the spanned range, remapped to subgrid line indexes `0..span`. The
 * subgrid lays its own items out against exactly these tracks, so its
 * tracks align with the parent's; its own `gap` and content
 * distribution on that axis do not apply.
 */
public data class SubgridAxis(
    public val trackSizes: List<Double>,
    public val gap: Double,
    public val lineNames: Map<String, List<Int>> = emptyMap(),
) {
    init {
        require(trackSizes.all { it.isFinite() && it >= 0.0 }) { "subgrid track sizes must be finite and >= 0" }
        require(gap.isFinite() && gap >= 0.0) { "subgrid gap must be finite and >= 0" }
    }
}

/**
 * The subgrid axes a parent grid hands to one grid item, per axis:
 * null on an axis the item does not declare `subgrid` on (or whose
 * parent tracks are not sized yet). The context belongs to that one
 * item's measure only — the engine scopes it to the item, so it never
 * leaks to siblings or descendants; a nested subgrid gets a fresh
 * context sliced from its own parent grid.
 */
public data class SubgridContext(public val columns: SubgridAxis? = null, public val rows: SubgridAxis? = null)

/**
 * This context shrunk by [padding]: the leading/trailing insets eat
 * into the first/last inherited track so the remaining track
 * boundaries stay aligned with the parent's (clamped at zero when an
 * inset exceeds its track, declared).
 */
internal fun SubgridContext?.deflatedBy(padding: Insets): SubgridContext? {
    if (this == null || padding == Insets.ZERO) return this
    fun SubgridAxis.deflate(leading: Double, trailing: Double): SubgridAxis {
        if (trackSizes.isEmpty() || (leading == 0.0 && trailing == 0.0)) return this
        val sizes = trackSizes.toMutableList()
        sizes[0] = max(0.0, sizes[0] - leading)
        sizes[sizes.lastIndex] = max(0.0, sizes[sizes.lastIndex] - trailing)
        return copy(trackSizes = sizes)
    }
    return SubgridContext(
        columns = columns?.deflate(padding.left, padding.right),
        rows = rows?.deflate(padding.top, padding.bottom),
    )
}

/**
 * What a [LayoutStrategy] can do while measuring: measure children through
 * the engine (so their own padding/size-spec/strategy apply) and read the
 * environment (density, font scale, text measurement).
 */
public interface MeasureScope {
    public val density: Float
    public val fontScale: Float
    public val textMeasurer: TextMeasurer

    /**
     * The [SubgridContext] the parent grid handed to the node being
     * measured, for a grid strategy to consume on the axes it declares
     * `subgrid`; null when there is no parent grid context (the
     * subgrid then degrades to auto tracks, declared in [GridLayout]).
     */
    public val subgridContext: SubgridContext?
        get() = null

    /** Measures [child] under [constraints] with the full engine rules. */
    public fun measure(child: UiNode, constraints: Constraints): MeasuredNode

    /**
     * Measures a grid item that declares `subgrid`, handing it the
     * parent tracks it spans per axis (null where it does not declare
     * subgrid or the parent tracks are not sized yet). The default
     * drops the context — the child degrades to auto tracks on its
     * subgrid axes — so a scope that cannot carry it still measures
     * correctly, just without track alignment. The engines override
     * this to scope the context to exactly this child's measure.
     */
    public fun measureWithSubgrid(
        child: UiNode,
        constraints: Constraints,
        columns: SubgridAxis?,
        rows: SubgridAxis?,
    ): MeasuredNode = measure(child, constraints)
}

/**
 * Arranges a node's children and reports the node's content size.
 *
 * Contract: [constraints] already account for the node's padding and
 * width/height spec (the engine applies those), child offsets are relative
 * to the content-box top-left, and the returned size should satisfy
 * [constraints] (the engine clamps defensively; children may then overflow,
 * which paint can clip). Child margins are the strategy's business: read
 * [marginInsets] and include them in the space a child occupies.
 * Out-of-flow children (`position: absolute`/`fixed`) never contribute to
 * the size and are not measured against this node: append them with
 * [placeOutOfFlowChildren] and the engine measures and places them
 * against their containing block (nearest ancestor that forms one, or
 * the viewport). A strategy invoked without the engine therefore leaves
 * them as zero-size placeholders, declared.
 */
public fun interface LayoutStrategy {
    public fun measure(node: UiNode, constraints: Constraints, scope: MeasureScope): MeasuredNode
}

/** Deterministic text measurement shared by layout (sizing) and paint (wrapping). */
public interface TextMeasurer {
    /**
     * Size of [text] rendered with [paint], wrapped to [maxWidth] dp
     * (unbounded when infinite), honoring maxLines/ellipsis.
     */
    public fun measure(text: String, paint: TextPaint, maxWidth: Double): Size

    /** The wrapped lines [measure] accounts for; paint surfaces may reuse them. */
    public fun wrap(text: String, paint: TextPaint, maxWidth: Double): List<String>
}

/**
 * Font-free deterministic measurer over [GlyphAdvances]: each glyph
 * advances by its own em fraction (narrow `i`/`l`/`t`, wide `m`/`w`),
 * letter spacing adds between glyphs, bold widens slightly, and
 * wrapping is greedy by measured word width with hard-breaking of
 * overlong words. It is an approximation by design — a preview must
 * size identically on every machine, which real font metrics do not
 * guarantee. A surface with real fonts can inject its own
 * [TextMeasurer] into [LayoutEngine]/[Renderer]; oracle evidence
 * records the measured delta of this approximation.
 */
public class DeterministicTextMeasurer : TextMeasurer {
    override fun measure(text: String, paint: TextPaint, maxWidth: Double): Size {
        if (text.isEmpty()) return Size(0.0, paint.effectiveLineHeight)
        val lines = wrap(text, paint, maxWidth)
        // The first line carries the indent inside the measured width;
        // a negative (hanging) indent makes that line wider than the
        // rest instead of pushing the block's width out.
        val width = lines.mapIndexed { index, line ->
            lineWidth(line, paint) + if (index == 0) paint.firstLineIndent else 0.0
        }.max()
        return Size(width, lines.size * paint.effectiveLineHeight)
    }

    override fun wrap(text: String, paint: TextPaint, maxWidth: Double): List<String> {
        if (text.isEmpty()) return listOf("")
        val lines = mutableListOf<String>()
        for ((index, paragraph) in text.split('\n').withIndex()) {
            // `text-indent` narrows (or, negative, widens) only the
            // block's first line; an indent at least the line width
            // still leaves one em so words hard-break instead of
            // collapsing to a glyph per line — declared approximation.
            val firstLineWidth = if (index == 0 && maxWidth.isFinite() && paint.firstLineIndent != 0.0) {
                max(paint.fontSize, maxWidth - paint.firstLineIndent)
            } else {
                maxWidth
            }
            wrapParagraph(paragraph, paint, maxWidth, firstLineWidth, lines)
        }
        if (lines.size <= paint.maxLines) return lines
        val kept = lines.take(paint.maxLines).toMutableList()
        if (paint.ellipsis && kept.isNotEmpty()) {
            // A single kept line is also the indented first line.
            val lastWidth = if (kept.size == 1 && maxWidth.isFinite()) {
                max(paint.fontSize, maxWidth - paint.firstLineIndent)
            } else {
                maxWidth
            }
            kept[kept.lastIndex] = ellipsize(kept.last(), paint, lastWidth)
        }
        return kept
    }

    /** Measured width of one unwrapped line, letter spacing included. */
    public fun lineWidth(line: String, paint: TextPaint): Double {
        if (line.isEmpty()) return 0.0
        val scale = if (paint.bold) BOLD_WIDENING else 1.0
        val glyphs = GlyphAdvances.textWidthEm(line) * paint.fontSize * scale
        return glyphs + paint.letterSpacing * (line.length - 1) +
            paint.wordSpacing * line.count { it == ' ' }
    }

    private fun ellipsize(line: String, paint: TextPaint, maxWidth: Double): String {
        var candidate = line
        while (candidate.isNotEmpty() && lineWidth(candidate + "…", paint) > maxWidth) {
            candidate = candidate.dropLast(1)
        }
        return candidate + "…"
    }

    /**
     * One greedy-wrap token: a word, or one soft-hyphen segment of a
     * word. [spaceBefore] joins it to the previous token with a space;
     * [hyphenAfter] marks a soft-hyphen break opportunity right after
     * it, painted as `-` only when the break is taken.
     */
    private class WrapToken(val text: String, val spaceBefore: Boolean, val hyphenAfter: Boolean)

    private fun wrapParagraph(
        paragraph: String,
        paint: TextPaint,
        maxWidth: Double,
        firstLineWidth: Double,
        out: MutableList<String>,
    ) {
        when (paint.whiteSpace) {
            // No soft wrapping: the paragraph is one line however wide.
            WhiteSpace.NoWrap, WhiteSpace.Pre -> {
                out += paragraph
                return
            }
            WhiteSpace.PreWrap, WhiteSpace.BreakSpaces -> {
                wrapPreserving(paragraph, paint, maxWidth, firstLineWidth, out)
                return
            }
            WhiteSpace.Normal, WhiteSpace.PreLine -> Unit
        }
        if (paragraph.isEmpty()) {
            out += ""
            return
        }
        if (paint.breakAll && maxWidth.isFinite()) {
            var line = StringBuilder()
            var lineMax = firstLineWidth
            for (char in paragraph) {
                if (char == SOFT_HYPHEN) continue
                if (line.isNotEmpty() && lineWidth(line.toString() + char, paint) > lineMax) {
                    out += line.toString()
                    line = StringBuilder()
                    lineMax = maxWidth
                    if (char == ' ') continue
                }
                line.append(char)
            }
            out += line.toString()
            return
        }
        // A space-only run is a real advance (the collapsed space
        // between inline boxes), not an empty line: keep it whole so
        // its measured width moves the next box.
        if (paragraph.all { it == ' ' }) {
            out += paragraph
            return
        }
        // Leading spaces belong to the run fragment (` y` after a
        // strong run); word splitting would drop them, so they are
        // re-attached to the first wrapped line below.
        val leading = paragraph.takeWhile { it == ' ' }
        val lines = mutableListOf<String>()
        var line = StringBuilder()
        var lineMax = firstLineWidth
        var lineEndsHyphen = false
        fun flush() {
            lines += line.toString() + if (lineEndsHyphen) "-" else ""
            line = StringBuilder()
            lineMax = maxWidth
            lineEndsHyphen = false
        }
        for (token in wrapTokens(paragraph.trimStart(' '), paint)) {
            var remaining = token.text
            // Hard-break tokens wider than a whole line.
            while (remaining.isNotEmpty() && lineWidth(remaining, paint) > lineMax) {
                if (line.isNotEmpty()) {
                    flush()
                    continue
                }
                val cut = fittingPrefix(remaining, paint, lineMax)
                lines += remaining.take(cut)
                remaining = remaining.drop(cut)
                lineMax = maxWidth
            }
            val separator = if (line.isEmpty() || !token.spaceBefore) "" else " "
            when {
                line.isEmpty() -> line.append(remaining)
                lineWidth(line.toString() + separator + remaining, paint) <= lineMax ->
                    line.append(separator).append(remaining)
                else -> {
                    flush()
                    line.append(remaining)
                }
            }
            lineEndsHyphen = token.hyphenAfter
        }
        // The final line never takes the soft-hyphen break.
        lineEndsHyphen = false
        flush()
        if (leading.isNotEmpty()) lines[0] = leading + lines[0]
        out += lines
    }

    /**
     * Greedy tokens for [text] (leading spaces already stripped):
     * words split on spaces, and — unless `hyphens: none` — each word
     * also splits at its soft hyphens into segments that join without
     * a space. Soft hyphens never reach the output text; a taken break
     * paints `-` instead (see [wrapParagraph]).
     */
    private fun wrapTokens(text: String, paint: TextPaint): List<WrapToken> {
        val tokens = mutableListOf<WrapToken>()
        for ((wordIndex, word) in text.split(' ').withIndex()) {
            val segments = if (paint.hyphens == Hyphens.None) {
                listOf(word.replace(SOFT_HYPHEN.toString(), ""))
            } else {
                word.split(SOFT_HYPHEN).filter { it.isNotEmpty() }.ifEmpty { listOf("") }
            }
            for ((segmentIndex, segment) in segments.withIndex()) {
                tokens += WrapToken(
                    text = segment,
                    spaceBefore = wordIndex > 0 && segmentIndex == 0,
                    hyphenAfter = segmentIndex < segments.lastIndex,
                )
            }
        }
        return tokens
    }

    /**
     * Soft-wrap keeping every space: tokens are space runs and words.
     * `pre-wrap` lets a space run hang at the wrap point (it does not
     * start the next line); `break-spaces` keeps the run on the line
     * it ends and breaks after it. The first line wraps against
     * [firstLineWidth] (`text-indent`), the rest against [maxWidth].
     */
    private fun wrapPreserving(
        paragraph: String,
        paint: TextPaint,
        maxWidth: Double,
        firstLineWidth: Double,
        out: MutableList<String>,
    ) {
        if (paragraph.isEmpty()) {
            out += ""
            return
        }
        val breakSpaces = paint.whiteSpace == WhiteSpace.BreakSpaces
        var line = StringBuilder()
        var lineMax = firstLineWidth
        fun flush() {
            out += line.toString()
            line = StringBuilder()
            lineMax = maxWidth
        }
        var index = 0
        while (index < paragraph.length) {
            val spaces = paragraph[index] == ' '
            var end = index
            while (end < paragraph.length && (paragraph[end] == ' ') == spaces) end++
            var token = paragraph.substring(index, end)
            index = end
            while (token.isNotEmpty()) {
                val candidate = line.toString() + token
                when {
                    lineWidth(candidate, paint) <= lineMax -> {
                        line.append(token)
                        token = ""
                    }
                    spaces && !breakSpaces -> {
                        // Hanging spaces: fill what fits, wrap, drop rest.
                        val remaining = lineMax - lineWidth(line.toString(), paint)
                        val room = if (remaining <= 0.0) 0 else fittingPrefix(token, paint, remaining)
                        line.append(token.take(room))
                        flush()
                        token = ""
                    }
                    line.isNotEmpty() -> flush()
                    else -> {
                        val cut = fittingPrefix(token, paint, lineMax)
                        line.append(token.take(cut))
                        token = token.drop(cut)
                        if (token.isNotEmpty()) flush()
                    }
                }
            }
        }
        flush()
    }

    /** Longest prefix of [word] fitting [maxWidth]; at least one glyph. */
    private fun fittingPrefix(word: String, paint: TextPaint, maxWidth: Double): Int {
        var cut = 1
        while (cut < word.length && lineWidth(word.take(cut + 1), paint) <= maxWidth) cut++
        return cut
    }

    private companion object {
        /** Medium/bold sans glyphs run a few percent wider than regular. */
        const val BOLD_WIDENING: Double = 1.06

        /** U+00AD: a break opportunity, rendered only when taken. */
        const val SOFT_HYPHEN: Char = '\u00AD'
    }
}

/**
 * Registry of layout strategies by id, plus the kind → strategy mapping.
 * Resolution order for a node: its `layout` prop, then the multicol
 * auto-selection (a node declaring `multicolCount` above one or a
 * definite `multicolWidth` in a block formatting context; the one
 * `layout` value it overrides is the frontend's automatic
 * `inline-flow`, since inline content is what flows into the columns),
 * then the kind mapping, then [fallbackId] for containers / leaf for
 * childless nodes. An unknown `layout` prop falls back instead of
 * crashing the preview; the node still renders, and coverage tooling
 * can flag the unknown id separately.
 */
public class LayoutRegistry internal constructor(
    private val strategies: Map<String, LayoutStrategy>,
    private val kindMapping: Map<NodeKind, String>,
    public val fallbackId: String,
) {
    public val strategyIds: Set<String> get() = strategies.keys

    public operator fun get(id: String): LayoutStrategy? = strategies[id]

    /** The strategy that will measure [node]. */
    public fun strategyFor(node: UiNode): LayoutStrategy {
        val explicit = node.propString("layout")
        if (explicit != null && explicit != INLINE_FLOW_ID) {
            strategies[explicit]?.let { return it }
        }
        if (node.isMulticolContainer()) strategies[MULTICOL_ID]?.let { return it }
        if (explicit != null) strategies[explicit]?.let { return it }
        kindMapping[node.kind]?.let { id -> strategies[id]?.let { return it } }
        val fallback = if (node.children.isEmpty()) LEAF_ID else fallbackId
        return strategies[fallback]
            ?: strategies.values.firstOrNull()
            ?: error("LayoutRegistry has no strategies; call includeDefaults() or register one")
    }

    public companion object {
        public const val FLEX_ROW_ID: String = "flex-row"
        public const val FLEX_COLUMN_ID: String = "flex-column"
        public const val STACK_ID: String = "stack"
        public const val GRID_ID: String = "grid"
        public const val INLINE_FLOW_ID: String = "inline-flow"
        public const val MULTICOL_ID: String = "multicol"
        public const val LEAF_ID: String = "leaf"
        public const val BUTTON_ID: String = "button"

        /** Registry with the built-in flex/stack/grid/inline-flow/multicol/leaf strategies and kind mapping. */
        public fun defaults(): LayoutRegistry = layoutStrategies { includeDefaults() }
    }
}

/** Builds a [LayoutRegistry]; see [LayoutRegistry] for resolution rules. */
public fun layoutStrategies(block: LayoutRegistryBuilder.() -> Unit): LayoutRegistry =
    LayoutRegistryBuilder().apply(block).build()

@PaintDsl
public class LayoutRegistryBuilder internal constructor() {
    private val strategies: MutableMap<String, LayoutStrategy> = LinkedHashMap()
    private val kindMapping: MutableMap<NodeKind, String> = LinkedHashMap()
    private var fallbackId: String = LayoutRegistry.FLEX_COLUMN_ID

    internal fun build(): LayoutRegistry =
        LayoutRegistry(LinkedHashMap(strategies), LinkedHashMap(kindMapping), fallbackId)

    /** Registers [strategy] under [id]; duplicate ids are an error unless [replace]. */
    public fun register(id: String, strategy: LayoutStrategy, replace: Boolean = false) {
        require(id.isNotBlank()) { "strategy id must not be blank" }
        require(replace || id !in strategies) {
            "Duplicate layout strategy '$id'; pass replace = true to override"
        }
        strategies[id] = strategy
    }

    /** Registers a strategy from a lambda: `strategy("masonry") { node, c, scope -> ... }`. */
    public fun strategy(id: String, replace: Boolean = false, measure: LayoutStrategy) {
        register(id, measure, replace)
    }

    /** Maps a node [kind] to a strategy [id] (the strategy may register later). */
    public fun mapKind(kind: NodeKind, id: String) {
        kindMapping[kind] = id
    }

    /** Strategy for unmapped containers (default: flex-column). */
    public fun fallback(id: String) {
        fallbackId = id
    }

    /** Built-in strategies and the shared-kind mapping; call once, then customize. */
    public fun includeDefaults() {
        register(LayoutRegistry.FLEX_ROW_ID, FlexLayout(horizontal = true), replace = true)
        register(LayoutRegistry.FLEX_COLUMN_ID, FlexLayout(horizontal = false), replace = true)
        register(LayoutRegistry.STACK_ID, StackLayout, replace = true)
        register(LayoutRegistry.GRID_ID, GridLayout, replace = true)
        register(LayoutRegistry.INLINE_FLOW_ID, InlineFlowLayout, replace = true)
        register(LayoutRegistry.MULTICOL_ID, MulticolLayout, replace = true)
        register(LayoutRegistry.LEAF_ID, LeafLayout, replace = true)
        register(LayoutRegistry.BUTTON_ID, ButtonLayout, replace = true)

        mapKind(NodeKinds.Row, LayoutRegistry.FLEX_ROW_ID)
        mapKind(NodeKinds.Column, LayoutRegistry.FLEX_COLUMN_ID)
        mapKind(NodeKinds.List, LayoutRegistry.FLEX_COLUMN_ID)
        mapKind(NodeKinds.Scroll, LayoutRegistry.FLEX_COLUMN_ID)
        mapKind(NodeKinds.Box, LayoutRegistry.STACK_ID)
        mapKind(NodeKinds.Stack, LayoutRegistry.STACK_ID)
        mapKind(NodeKinds.Surface, LayoutRegistry.STACK_ID)
        mapKind(NodeKinds.Card, LayoutRegistry.STACK_ID)
        mapKind(NodeKinds.Scaffold, LayoutRegistry.STACK_ID)
        mapKind(NodeKinds.Dialog, LayoutRegistry.STACK_ID)
        mapKind(NodeKinds.Button, LayoutRegistry.BUTTON_ID)
        mapKind(NodeKinds.Chip, LayoutRegistry.STACK_ID)
        mapKind(NodeKinds.Grid, LayoutRegistry.GRID_ID)
    }
}

/**
 * Measures and places an IR tree. Owns padding and the style width/height
 * spec for every node; strategies only arrange children inside the content
 * box. Stateless and reusable across trees with the same environment.
 */
public class LayoutEngine(
    public val registry: LayoutRegistry = LayoutRegistry.defaults(),
    public val textMeasurer: TextMeasurer = DeterministicTextMeasurer(),
    public val density: Float = 1f,
    public val fontScale: Float = 1f,
) {
    /**
     * Lays [root] out in [viewport]; the root may use the full viewport
     * size. Out-of-flow descendants resolve against their containing
     * block: the nearest positioned/transformed/flagged ancestor for
     * `absolute`, the nearest transformed/flagged ancestor for `fixed`,
     * and the viewport (the initial containing block) for whatever no
     * ancestor captures.
     */
    public fun layout(root: UiNode, viewport: Viewport): PlacedNode {
        val constraints = Constraints(
            maxWidth = viewport.widthDp,
            maxHeight = viewport.heightDp,
        )
        val viewportSize = Size(viewport.widthDp, viewport.heightDp)
        val measured = resolveOutOfFlow(
            measured = measureNode(root, constraints),
            absoluteBlock = viewportSize,
            fixedBlock = viewportSize,
            density = density,
            fontScale = fontScale,
            measureChild = { child, childConstraints -> measureNode(child, childConstraints) },
        )
        return measured.placeAt(Point.ZERO)
    }

    /**
     * Measures [node] under [constraints] (padding and size spec
     * applied). A standalone measure has no viewport, so out-of-flow
     * descendants no ancestor inside the subtree captures resolve
     * against this node's box instead of the viewport — declared
     * fallback; [layout] is the viewport-true entry point.
     */
    public fun measure(node: UiNode, constraints: Constraints): MeasuredNode {
        val measured = measureNode(node, constraints)
        return resolveOutOfFlow(
            measured = measured,
            absoluteBlock = measured.size,
            fixedBlock = measured.size,
            density = density,
            fontScale = fontScale,
            measureChild = { child, childConstraints -> measureNode(child, childConstraints) },
        )
    }

    /**
     * Recursive measure; out-of-flow leftovers stay pending for the
     * caller. [subgrid] is the parent grid's track context for this
     * node alone: it reaches the strategy through the scope (padding
     * deflated, so track boundaries stay aligned) and is not passed
     * to children — they start with no context unless this node's
     * strategy hands them their own.
     */
    private fun measureNode(node: UiNode, constraints: Constraints, subgrid: SubgridContext? = null): MeasuredNode {
        // `display: none` (and the visible=false marker) generates no
        // box: zero size, no children measured. Parent strategies may
        // still add the node's margins around the zero box — declared
        // limit, margins of a removed box are not collapsed here.
        if (node.isLayoutRemoved()) return MeasuredNode(node, Size.ZERO, emptyList())
        val padding = node.paddingInsets
        val specified = applySizeSpec(node, constraints)
        // A list marker reserves its box at the content inline start
        // (see PseudoElements.kt): children measure in what remains
        // and shift right by the reserve, the node grows by it, and
        // its height floors at the marker's line height.
        val markerReserve = node.markerReserve(textMeasurer)
        val contentConstraints = specified.deflate(padding)
            .deflate(Insets(markerReserve, 0.0, 0.0, 0.0))
        val scope = EngineScope(subgrid.deflatedBy(padding))
        val content = registry.strategyFor(node).measure(node, contentConstraints, scope)
        val total = specified.constrain(
            Size(
                width = content.size.width + padding.horizontal + markerReserve,
                height = max(content.size.height, node.markerLineHeight()) + padding.vertical,
            ),
        )
        val children = content.children.map { child ->
            // CSS relative positioning: the child laid out in flow, then
            // shifts by its offsets (left/top win over right/bottom)
            // without moving siblings or resizing this container. A
            // fraction offset resolves against this content box.
            val shift = relativeShift(
                child.measured.node,
                Size(
                    max(0.0, total.width - padding.horizontal),
                    max(0.0, total.height - padding.vertical),
                ),
                density,
                fontScale,
            )
            PlacedChild(
                offset = Point(
                    child.offset.x + padding.left + markerReserve + shift.x,
                    child.offset.y + padding.top + shift.y,
                ),
                measured = child.measured,
            )
        }
        val measured = MeasuredNode(node, total, children)
        // A node that forms a containing block resolves its pending
        // out-of-flow descendants against its own (untransformed) box:
        // positioned captures `absolute` only, transformed/flagged
        // captures `fixed` too. Nearest such ancestor wins, so deeper
        // containing-block subtrees already resolved theirs and the
        // containingBlockResolved flag keeps this pass — and the root
        // viewport pass — from re-placing them. Whatever no ancestor
        // captures stays pending for the viewport at the root.
        val absoluteBlock = if (node.formsAbsoluteContainingBlock()) total else null
        val fixedBlock = if (node.formsFixedContainingBlock()) total else null
        return if (absoluteBlock != null || fixedBlock != null) {
            resolveOutOfFlow(
                measured = measured,
                absoluteBlock = absoluteBlock,
                fixedBlock = fixedBlock,
                density = density,
                fontScale = fontScale,
                measureChild = { child, childConstraints -> measureNode(child, childConstraints) },
            )
        } else {
            measured
        }
    }

    /**
     * Tightens [constraints] per the node's style width/height spec and
     * its own min/max size props (see NodeProps.kt: `minWidth`/`maxWidth`/
     * `minHeight`/`maxHeight`, QML `layoutMinimumWidth` and friends).
     *
     * Fixed pins the axis, Fill pins it to the offered max (when bounded),
     * Fraction pins it to a share of the offered max, Wrap leaves it loose
     * between the effective minimum and maximum.
     *
     * A pinned axis (Fixed/Fraction, and Fill by construction) is *not*
     * inflated by the incoming minimum: that minimum is a parent's stretch
     * request (flex cross-axis stretch, stack/grid tight cells, weighted
     * shares), and a node that declared its own width/height keeps it,
     * positioned by the parent's alignment instead. The incoming maximum
     * still caps the pin — a parent never has to make room beyond what it
     * offered. The node's own min/max props are different from the parent
     * minimum: they are part of the node's declared size, so `minWidth`
     * raises a smaller Fixed width and `maxWidth` caps a larger one
     * (own minimum wins over own maximum when they conflict, as in CSS;
     * the parent maximum caps both). For Wrap the effective range is the
     * incoming range narrowed by the own props, so a stretch minimum is
     * likewise capped by an own `maxWidth`.
     */
    private fun applySizeSpec(node: UiNode, constraints: Constraints): Constraints {
        val (minWidth, maxWidth) = applyAxisSpec(
            spec = node.style.width,
            minOffered = constraints.minWidth,
            maxOffered = constraints.maxWidth,
            ownMin = node.minSizeProp(true, density, fontScale, basis = constraints.maxWidth),
            ownMax = node.maxSizeProp(true, density, fontScale, basis = constraints.maxWidth),
        )
        val (minHeight, maxHeight) = applyAxisSpec(
            spec = node.style.height,
            minOffered = constraints.minHeight,
            maxOffered = constraints.maxHeight,
            ownMin = node.minSizeProp(false, density, fontScale, basis = constraints.maxHeight),
            ownMax = node.maxSizeProp(false, density, fontScale, basis = constraints.maxHeight),
        )
        return Constraints(
            minWidth = minWidth,
            maxWidth = maxWidth,
            minHeight = minHeight,
            maxHeight = maxHeight,
        )
    }

    /** Effective (min, max) for one axis; see [applySizeSpec] for the rules. */
    private fun applyAxisSpec(
        spec: SizeSpec?,
        minOffered: Double,
        maxOffered: Double,
        ownMin: Double?,
        ownMax: Double?,
    ): Pair<Double, Double> {
        val pinned: Double? = when (spec) {
            null, SizeSpec.Wrap -> null
            is SizeSpec.Fixed -> spec.dp
            SizeSpec.Fill -> if (maxOffered.isFinite()) maxOffered else null
            is SizeSpec.Fraction -> if (maxOffered.isFinite()) maxOffered * spec.fraction else null
            is SizeSpec.Calc -> if (maxOffered.isFinite()) spec.resolve(maxOffered) else null
        }
        if (pinned != null) {
            var size = pinned
            // Own maximum caps the pin, own minimum raises it (minimum
            // wins a min > max conflict), parent maximum caps the result.
            // The parent minimum deliberately does not participate.
            if (ownMax != null) size = minOf(size, ownMax)
            if (ownMin != null) size = maxOf(size, ownMin)
            size = minOf(size, maxOffered).coerceAtLeast(0.0)
            return size to size
        }
        // Loose axis: narrow the offered range by the own props. An own
        // minimum above the own maximum wins over that maximum, but the
        // parent maximum still caps it; a parent stretch minimum is
        // capped by the resulting maximum instead of exceeding it.
        val ownFloor = ownMin ?: 0.0
        val cap = minOf(maxOffered, ownMax ?: Double.POSITIVE_INFINITY)
        val effectiveMax = if (ownFloor > cap) minOf(ownFloor, maxOffered) else cap
        val effectiveMin = minOf(maxOf(minOffered, ownFloor), effectiveMax)
        return effectiveMin to effectiveMax
    }

    private inner class EngineScope(override val subgridContext: SubgridContext?) : MeasureScope {
        override val density: Float get() = this@LayoutEngine.density
        override val fontScale: Float get() = this@LayoutEngine.fontScale
        override val textMeasurer: TextMeasurer get() = this@LayoutEngine.textMeasurer

        override fun measure(child: UiNode, constraints: Constraints): MeasuredNode =
            this@LayoutEngine.measureNode(child, constraints)

        override fun measureWithSubgrid(
            child: UiNode,
            constraints: Constraints,
            columns: SubgridAxis?,
            rows: SubgridAxis?,
        ): MeasuredNode = this@LayoutEngine.measureNode(child, constraints, SubgridContext(columns, rows))
    }
}
