package dev.rotalexdev.anything.preview.unified.render.incremental

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.ir.diff.SubtreeHash
import dev.rotalexdev.anything.preview.unified.ir.diff.SubtreeHasher
import dev.rotalexdev.anything.preview.unified.render.Argb
import dev.rotalexdev.anything.preview.unified.render.BlendMode
import dev.rotalexdev.anything.preview.unified.render.DisplayList
import dev.rotalexdev.anything.preview.unified.render.DisplayListBuilder
import dev.rotalexdev.anything.preview.unified.render.Isolation
import dev.rotalexdev.anything.preview.unified.render.LayoutRegistry
import dev.rotalexdev.anything.preview.unified.render.NodePainters
import dev.rotalexdev.anything.preview.unified.render.PaintCommand
import dev.rotalexdev.anything.preview.unified.render.PaintScope
import dev.rotalexdev.anything.preview.unified.render.PlacedNode
import dev.rotalexdev.anything.preview.unified.render.RenderResult
import dev.rotalexdev.anything.preview.unified.render.RenderTheme
import dev.rotalexdev.anything.preview.unified.render.Renderer
import dev.rotalexdev.anything.preview.unified.render.Size
import dev.rotalexdev.anything.preview.unified.render.Stroke
import dev.rotalexdev.anything.preview.unified.render.TextAlign
import dev.rotalexdev.anything.preview.unified.render.TextPaint
import dev.rotalexdev.anything.preview.unified.render.blendModeProp
import dev.rotalexdev.anything.preview.unified.render.clipPathShape
import dev.rotalexdev.anything.preview.unified.render.filterOpacity
import dev.rotalexdev.anything.preview.unified.render.isPaintHidden
import dev.rotalexdev.anything.preview.unified.render.isolationProp
import dev.rotalexdev.anything.preview.unified.render.maskGradientCommands
import dev.rotalexdev.anything.preview.unified.render.nodeBackground
import dev.rotalexdev.anything.preview.unified.render.paintChildrenWithScroll
import dev.rotalexdev.anything.preview.unified.render.paintChromeWithBackground
import dev.rotalexdev.anything.preview.unified.render.paintFilterDropShadow
import dev.rotalexdev.anything.preview.unified.render.paintMarker
import dev.rotalexdev.anything.preview.unified.render.toArgb
import dev.rotalexdev.anything.preview.unified.render.transformAffine
import dev.rotalexdev.anything.preview.unified.render.withCssAnimationsSampled
import kotlin.math.min

/**
 * Incremental renderer (9A + 4C): incremental layout plus a paint cache
 * keyed by (subtree hash, absolute bounds, mode/theme fingerprint).
 *
 * Paint commands carry absolute bounds, so bounds are part of the key:
 * an unchanged subtree that merely moved repaints (its commands really
 * are different), an unchanged subtree at the same place reuses its
 * whole command list without visiting descendants. Combined with the
 * layout cache, a one-leaf edit measures and paints only the dirty
 * path; everything else is hash lookups.
 *
 * In [RenderMode.FAITHFUL] the produced [DisplayList] equals the stock
 * [Renderer]'s for the same tree/viewport/theme/painters (chrome,
 * placeholder and clip rules mirrored from `Renderer`, equivalence
 * tested). In [RenderMode.FAST] the declared approximations of
 * [ModeRenderOptions] apply. This file lives in the preview-render
 * module, so it may use the module-internal [PaintScope] constructor
 * exactly as `Renderer` does.
 */
public class IncrementalRenderer(
    public val theme: RenderTheme = RenderTheme.LIGHT,
    public val registry: LayoutRegistry = LayoutRegistry.defaults(),
    public val painters: NodePainters = NodePainters.defaults(),
    public val paintViewportBackground: Boolean = true,
    public val placeholderUnknown: Boolean = true,
    public val paintersVersion: String = "defaults-1",
    public val maxPaintCacheEntries: Int = 8_192,
    /** Shared with the differ/layout so each subtree hashes once per pass. */
    public val hasher: SubtreeHasher = SubtreeHasher(IncrementalLayoutEngine.RENDER_HASH_CONFIG),
) {
    init {
        require(maxPaintCacheEntries > 0) { "maxPaintCacheEntries must be > 0" }
    }

    // Viewport is part of the key: `background-attachment: fixed`
    // layers position against it, so a resized viewport repaints.
    private data class PaintKey(
        val subtree: SubtreeHash,
        val bounds: Bounds,
        val viewport: Bounds,
        val fingerprint: String,
    )

    private val paintCache = LinkedHashMap<PaintKey, List<PaintCommand>>(256, 0.75f, true)
    private val layoutEngines = HashMap<RenderMode, IncrementalLayoutEngine>()

    public var paintCacheHits: Long = 0L
        private set
    public var paintCacheMisses: Long = 0L
        private set

    /** Nodes whose chrome/painter actually ran, cumulative. */
    public var paintedNodes: Long = 0L
        private set

    /** Nodes inside subtrees served from the paint cache, cumulative. */
    public var reusedPaintNodes: Long = 0L
        private set

    public val paintCacheSize: Int get() = paintCache.size

    /** Layout engine for [mode]; one per mode so measurers never mix. */
    public fun layoutEngine(mode: RenderMode): IncrementalLayoutEngine = layoutEngines.getOrPut(mode) {
        IncrementalLayoutEngine(
            registry = registry,
            textMeasurer = ModeRenderOptions.of(mode).textMeasurer,
            registryVersion = paintersVersion,
            hasher = hasher,
        )
    }

    /**
     * Renders [root] with CSS animations sampled at [timeMs], the
     * same deterministic clock [Renderer.render] takes, so
     * [RenderMode.FAITHFUL] output equals the stock renderer's at
     * the same time. Sampling rewrites animated nodes before layout,
     * so their subtree hashes change with time and the caches miss
     * exactly where the animation moved something.
     */
    public fun render(
        root: UiNode,
        viewport: Viewport,
        mode: RenderMode = RenderMode.FAITHFUL,
        timeMs: Double = 0.0,
    ): RenderResult {
        val options = ModeRenderOptions.of(mode)
        val placed = layoutEngine(mode).layout(root.withCssAnimationsSampled(timeMs), viewport)
        val boundsById = placed.boundsById()
        val builder = DisplayListBuilder()
        if (paintViewportBackground) {
            builder.rect(viewport.bounds, fill = theme.background)
        }
        builder.addAll(paintSubtree(placed, viewport.bounds, options))
        val displayList = DisplayList(
            builder.build(),
            Size(viewport.widthDp, viewport.heightDp),
            boundsById,
        )
        return RenderResult(displayList, placed)
    }

    public fun clearCaches() {
        paintCache.clear()
        layoutEngines.values.forEach { it.clearCache() }
    }

    public fun resetStats() {
        paintCacheHits = 0L
        paintCacheMisses = 0L
        paintedNodes = 0L
        reusedPaintNodes = 0L
        layoutEngines.values.forEach { it.resetStats() }
    }

    public fun statsSummary(): String {
        val layout = layoutEngines.entries.joinToString(" ") { (mode, engine) ->
            "${mode.name.lowercase()}[${engine.statsSummary()}]"
        }
        return "paint hits=$paintCacheHits misses=$paintCacheMisses painted=$paintedNodes " +
            "reused=$reusedPaintNodes entries=${paintCache.size} $layout"
    }

    private fun fingerprint(options: ModeRenderOptions): String =
        "${options.fingerprint};theme=${theme.hashCode()};painters=$paintersVersion;" +
            "placeholderUnknown=$placeholderUnknown"

    private fun paintSubtree(placed: PlacedNode, viewport: Bounds, options: ModeRenderOptions): List<PaintCommand> {
        val key = PaintKey(hasher.hash(placed.node), placed.bounds, viewport, fingerprint(options))
        paintCache[key]?.let { cached ->
            paintCacheHits++
            reusedPaintNodes += placed.node.nodeCount
            return cached
        }
        paintCacheMisses++
        paintedNodes++
        val builder = DisplayListBuilder()
        paintNode(builder, placed, viewport, options)
        val commands = builder.build()
        paintCache[key] = commands
        while (paintCache.size > maxPaintCacheEntries) {
            val eldest = paintCache.entries.iterator()
            val eldestKey = eldest.next().key
            check(paintCache.remove(eldestKey) != null)
        }
        return commands
    }

    /** Mirrors Renderer.paintNode / paintNodeContent, with cache + mode hooks. */
    private fun paintNode(
        builder: DisplayListBuilder,
        placed: PlacedNode,
        viewport: Bounds,
        options: ModeRenderOptions,
    ) {
        if (placed.node.isPaintHidden()) return
        // Same paint-time transform wrap as Renderer.paintNode; the
        // incremental layout engine runs at density/fontScale 1.
        val affine = placed.node.transformAffine(placed.bounds)
        if (affine != null && !affine.isIdentity) {
            builder.transform(affine, nodeId = placed.node.id) {
                paintNodeAlpha(this, placed, viewport, options)
            }
        } else {
            paintNodeAlpha(builder, placed, viewport, options)
        }
    }

    private fun paintNodeAlpha(
        builder: DisplayListBuilder,
        placed: PlacedNode,
        viewport: Bounds,
        options: ModeRenderOptions,
    ) {
        // Same layer as Renderer.paintNodeLayer: opacity and
        // filter: opacity() as one group alpha, mix-blend-mode and
        // isolation on the same layer, then clip-path / mask-image /
        // drop-shadow around the content (paintNodeClipped).
        val node = placed.node
        val alpha = (node.style.alpha?.toDouble() ?: 1.0) * node.filterOpacity()
        val blendMode = node.blendModeProp()
        val isolation = node.isolationProp()
        val layered = alpha < 1.0 || blendMode != BlendMode.Normal || isolation == Isolation.Isolate
        if (layered) {
            builder.group(
                alpha = alpha,
                blendMode = blendMode,
                isolation = isolation,
                nodeId = node.id,
            ) {
                paintNodeClipped(this, placed, viewport, options)
            }
        } else {
            paintNodeClipped(builder, placed, viewport, options)
        }
    }

    /** Mirrors Renderer.paintNodeClipped: drop-shadow, clip, mask. */
    private fun paintNodeClipped(
        builder: DisplayListBuilder,
        placed: PlacedNode,
        viewport: Bounds,
        options: ModeRenderOptions,
    ) {
        val node = placed.node
        val corner = node.style.cornerRadius ?: defaultCorner(node)
        builder.paintFilterDropShadow(node, placed.bounds, corner)
        val shape = node.clipPathShape(placed.bounds)
        val mask = node.maskGradientCommands(placed.bounds)
        val content: DisplayListBuilder.() -> Unit = {
            if (shape != null) {
                clip(shape, nodeId = node.id) {
                    paintNodeContent(this, placed, viewport, options)
                }
            } else {
                paintNodeContent(this, placed, viewport, options)
            }
        }
        if (mask.isNotEmpty()) {
            builder.mask(mask, nodeId = node.id) { content() }
        } else {
            builder.content()
        }
    }

    private fun paintNodeContent(
        builder: DisplayListBuilder,
        placed: PlacedNode,
        viewport: Bounds,
        options: ModeRenderOptions,
    ) {
        val node = placed.node
        val bounds = placed.bounds
        val corner = node.style.cornerRadius ?: defaultCorner(node)
        val color = node.style.background?.toArgb() ?: defaultBackground(node)
        val background = node.nodeBackground()

        // Same chrome as Renderer (shadow, background color and
        // layers, border, then content; `background-clip: text`
        // collects content first — see Background.kt). The incremental
        // layout engine runs at density/fontScale 1.
        builder.paintChromeWithBackground(
            placed = placed,
            corner = corner,
            color = color,
            background = background,
            viewport = viewport,
            density = 1f,
            fontScale = 1f,
            paintShadow = options.paintShadows,
        ) {
            // Same list-marker chrome as Renderer.paintNodeContent.
            paintMarker(node, bounds, theme, options.textMeasurer)

            val painter = painters.painterFor(node)
            when {
                painter != null -> {
                    val inner = DisplayListBuilder()
                    painter.paint(PaintScope(inner, node, bounds, theme, options.textMeasurer))
                    val painted = inner.build()
                    addAll(if (options.placeholderImages) placeholderImages(painted) else painted)
                }
                placeholderUnknown && placed.children.isEmpty() && !isSilentKind(node) ->
                    paintPlaceholder(this, node, bounds, options)
                else -> Unit
            }

            // Same scroll rules as Renderer (see Scroll.kt); the
            // wrappers are emitted around the cached child commands,
            // so the paint cache key needs no scroll state.
            paintChildrenWithScroll(
                placed,
                corner,
                color != null || background?.paintsLayer == true,
                theme,
                1f,
                1f,
            ) { child ->
                addAll(paintSubtree(child, viewport, options))
            }
        }
    }

    /** Fast mode: image commands become labeled placeholders, recursively. */
    private fun placeholderImages(commands: List<PaintCommand>): List<PaintCommand> = commands.flatMap { command ->
        when (command) {
            is PaintCommand.Image -> listOf(
                PaintCommand.RoundRect(
                    bounds = command.bounds,
                    cornerRadius = command.cornerRadius,
                    fill = theme.track.multipliedAlpha(0.5),
                    stroke = Stroke(theme.outline, 1.0),
                    nodeId = command.nodeId,
                ),
                PaintCommand.Text(
                    text = "image",
                    bounds = command.bounds,
                    paint = TextPaint(color = theme.muted, fontSize = 11.0, align = TextAlign.Center),
                    nodeId = command.nodeId,
                ),
            )
            is PaintCommand.Clip -> listOf(command.copy(commands = placeholderImages(command.commands)))
            is PaintCommand.Transform -> listOf(command.copy(commands = placeholderImages(command.commands)))
            is PaintCommand.Group -> listOf(command.copy(commands = placeholderImages(command.commands)))
            else -> listOf(command)
        }
    }

    private fun paintPlaceholder(
        builder: DisplayListBuilder,
        node: UiNode,
        bounds: Bounds,
        options: ModeRenderOptions,
    ) {
        if (bounds.width <= 0.0 || bounds.height <= 0.0) return
        builder.roundRect(
            bounds,
            radius = 4.0,
            fill = theme.track.multipliedAlpha(0.5),
            stroke = Stroke(theme.outline, 1.0),
            nodeId = node.id,
        )
        if (options.labelUnknownPlaceholders) {
            builder.text(
                text = node.kind.id,
                bounds = bounds,
                paint = TextPaint(color = theme.muted, fontSize = 11.0, align = TextAlign.Center),
                nodeId = node.id,
            )
        }
    }

    private fun isSilentKind(node: UiNode): Boolean = node.kind in SILENT_KINDS

    private fun defaultCorner(node: UiNode): Double = when (node.kind) {
        NodeKinds.Card, NodeKinds.Surface -> 12.0
        NodeKinds.Dialog -> 28.0
        NodeKinds.Button, NodeKinds.Chip -> min(20.0, 20.0)
        NodeKinds.TextField -> 4.0
        else -> 0.0
    }

    private fun defaultBackground(node: UiNode): Argb? = when (node.kind) {
        NodeKinds.Card, NodeKinds.Surface, NodeKinds.Dialog,
        NodeKinds.TopBar, NodeKinds.BottomBar,
        -> theme.surface
        else -> null
    }

    private companion object {
        val SILENT_KINDS: Set<NodeKind> = setOf(
            NodeKinds.Column, NodeKinds.Row, NodeKinds.Box, NodeKinds.Stack,
            NodeKinds.Grid, NodeKinds.Scroll, NodeKinds.List, NodeKinds.Spacer,
            NodeKinds.Scaffold, NodeKinds.Surface, NodeKinds.Card, NodeKinds.Dialog,
            NodeKinds.TopBar, NodeKinds.BottomBar,
        )
    }
}
