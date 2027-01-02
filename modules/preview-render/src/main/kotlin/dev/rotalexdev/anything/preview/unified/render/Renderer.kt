package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import kotlin.math.min

/*
 * IR → [DisplayList]: layout (via [LayoutEngine]) then paint, in one pass
 * that also produces the bounds map, so the three artifacts always agree.
 *
 * Paint is registrable per node kind, mirroring layout strategies:
 * ```
 * val painters = nodePainters {
 *     includeDefaults()
 *     painter(NodeKind("acme.chart")) { out.rect(bounds, fill = theme.primary) }
 * }
 * val result = Renderer(painters = painters).render(root, viewport)
 * ```
 * Cross-cutting paint (background, border, elevation shadow, alpha group,
 * clipping children to a rounded corner) is the renderer's, applied to
 * every node before its kind painter runs; children paint after the
 * painter, so a button's label child draws over the button's background.
 */

/** Colors the default painters use when a node does not specify its own. */
public data class RenderTheme(
    public val background: Argb = Argb.rgb(255, 255, 255),
    public val surface: Argb = Argb.rgb(255, 255, 255),
    public val primary: Argb = Argb.rgb(0x67, 0x50, 0xA4),
    public val onPrimary: Argb = Argb.WHITE,
    public val onSurface: Argb = Argb.rgb(0x1C, 0x1B, 0x1F),
    public val muted: Argb = Argb.rgb(0x49, 0x45, 0x4F),
    public val outline: Argb = Argb.rgb(0x79, 0x74, 0x7E),
    public val track: Argb = Argb.rgb(0xE7, 0xE0, 0xEC),
    public val error: Argb = Argb.rgb(0xB3, 0x26, 0x1E),
) {
    public companion object {
        public val LIGHT: RenderTheme = RenderTheme()

        public val DARK: RenderTheme = RenderTheme(
            background = Argb.rgb(0x14, 0x12, 0x18),
            surface = Argb.rgb(0x21, 0x1F, 0x26),
            primary = Argb.rgb(0xD0, 0xBC, 0xFF),
            onPrimary = Argb.rgb(0x38, 0x1E, 0x72),
            onSurface = Argb.rgb(0xE6, 0xE0, 0xE9),
            muted = Argb.rgb(0xCA, 0xC4, 0xD0),
            outline = Argb.rgb(0x93, 0x8F, 0x99),
            track = Argb.rgb(0x4A, 0x44, 0x58),
            error = Argb.rgb(0xF2, 0xB8, 0xB5),
        )
    }
}

/** What a [NodePainter] sees: where to emit, what node, its bounds, the theme. */
public class PaintScope internal constructor(
    public val out: DisplayListBuilder,
    public val node: UiNode,
    public val bounds: Bounds,
    public val theme: RenderTheme,
    public val textMeasurer: TextMeasurer,
) {
    /** Bounds inside the node's padding: where its own content paints. */
    public val contentBounds: Bounds get() = bounds.insetBy(node.paddingInsets)

    /** Text paint from the node's props over [defaultColor]. */
    public fun textPaint(defaultColor: Argb, defaultSize: Double = 14.0): TextPaint =
        node.textPaint(defaultColor, defaultSize)
}

/** Paints one node kind's own content (not background/border/children). */
public fun interface NodePainter {
    public fun paint(scope: PaintScope)
}

/** Registry of [NodePainter]s by kind; unregistered kinds paint nothing extra. */
public class NodePainters internal constructor(private val painters: Map<NodeKind, NodePainter>) {
    public val kinds: Set<NodeKind> get() = painters.keys

    public fun painterFor(node: UiNode): NodePainter? = painters[node.kind]

    public companion object {
        /** Painters for every shared content/control kind. */
        public fun defaults(): NodePainters = nodePainters { includeDefaults() }
    }
}

/** Builds a [NodePainters] registry. */
public fun nodePainters(block: NodePaintersBuilder.() -> Unit): NodePainters =
    NodePaintersBuilder().apply(block).build()

@PaintDsl
public class NodePaintersBuilder internal constructor() {
    private val painters: MutableMap<NodeKind, NodePainter> = LinkedHashMap()

    internal fun build(): NodePainters = NodePainters(LinkedHashMap(painters))

    /** Registers [painter] for [kind]; duplicates are an error unless [replace]. */
    public fun painter(kind: NodeKind, replace: Boolean = false, painter: NodePainter) {
        require(replace || kind !in painters) {
            "Duplicate painter for kind '${kind.id}'; pass replace = true to override"
        }
        painters[kind] = painter
    }

    /** Registers a painter from a lambda with [PaintScope] as receiver. */
    public fun painter(kind: NodeKind, replace: Boolean = false, paint: PaintScope.() -> Unit) {
        painter(kind, replace, NodePainter { scope -> scope.paint() })
    }

    /** Built-in painters for the shared kinds; call once, then customize. */
    public fun includeDefaults() {
        for ((kind, painter) in DefaultPainters.all) {
            painters[kind] = painter
        }
    }
}

/** Result of one render: the display list plus the placed tree behind it. */
public class RenderResult(public val displayList: DisplayList, public val placedRoot: PlacedNode) {
    public val boundsByNodeId: Map<String, Bounds> get() = displayList.boundsByNodeId
}

/**
 * Renders IR trees to display lists. Stateless apart from its configuration;
 * reuse one renderer for many trees.
 *
 * @param paintViewportBackground emit a full-viewport background rect first.
 * @param placeholderUnknown draw a labeled outline for leaf kinds with no
 *   painter and no children, instead of leaving them invisible.
 */
public class Renderer(
    public val theme: RenderTheme = RenderTheme.LIGHT,
    public val layoutEngine: LayoutEngine = LayoutEngine(),
    public val painters: NodePainters = NodePainters.defaults(),
    public val paintViewportBackground: Boolean = true,
    public val placeholderUnknown: Boolean = true,
) {
    /**
     * Renders [root] with CSS animations sampled at [timeMs]
     * milliseconds on the deterministic animation clock (see
     * AnimationSampler.kt). The default samples at time zero — the
     * state a browser paints on load, delay/fill included — and a
     * tree without animations renders exactly as it always did.
     * Sampling happens before layout, so animated sizes and offsets
     * reflow; the placed tree in the result is the sampled tree.
     */
    public fun render(root: UiNode, viewport: Viewport, timeMs: Double = 0.0): RenderResult {
        val placed = layoutEngine.layout(root.withCssAnimationsSampled(timeMs), viewport)
        val boundsById = placed.boundsById()
        val displayList = displayList(Size(viewport.widthDp, viewport.heightDp), boundsById) {
            if (paintViewportBackground) {
                rect(viewport.bounds, fill = theme.background)
            }
            paintNode(placed, viewport.bounds)
        }
        return RenderResult(displayList, placed)
    }

    private fun DisplayListBuilder.paintNode(placed: PlacedNode, viewport: Bounds) {
        if (placed.node.isPaintHidden()) return
        // CSS transform is paint-time: layout bounds stay the
        // untransformed box, and the node plus its descendants paint
        // under the composed affine (around the transform origin).
        // No transform — or an identity one — emits exactly the
        // commands an untransformed node always did.
        val affine = placed.node.transformAffine(
            placed.bounds,
            layoutEngine.density,
            layoutEngine.fontScale,
        )
        if (affine != null && !affine.isIdentity) {
            transform(affine, nodeId = placed.node.id) { paintNodeLayer(placed, viewport) }
        } else {
            paintNodeLayer(placed, viewport)
        }
    }

    /**
     * The node's own layer effects, outermost first: one group carrying
     * alpha, `mix-blend-mode` and `isolation` together (a single layer,
     * as CSS composites the element), then `clip-path` clipping the
     * element's whole painting — background, shadow, content and
     * children — inside that layer. A node declaring none of them emits
     * exactly the commands it always did. `background-blend-mode`
     * blends the background layers inside the chrome instead (see
     * Background.kt).
     */
    private fun DisplayListBuilder.paintNodeLayer(placed: PlacedNode, viewport: Bounds) {
        val node = placed.node
        // CSS opacity and filter: opacity() composite as one group
        // alpha, as the element's single layer.
        val alpha = (node.style.alpha?.toDouble() ?: 1.0) * node.filterOpacity()
        val blendMode = node.blendModeProp()
        val isolation = node.isolationProp()
        val layered = alpha < 1.0 || blendMode != BlendMode.Normal || isolation == Isolation.Isolate
        if (layered) {
            group(alpha = alpha, blendMode = blendMode, isolation = isolation, nodeId = node.id) {
                paintNodeClipped(placed, viewport)
            }
        } else {
            paintNodeClipped(placed, viewport)
        }
    }

    private fun DisplayListBuilder.paintNodeClipped(placed: PlacedNode, viewport: Bounds) {
        val node = placed.node
        val corner = node.style.cornerRadius ?: defaultCorner(node)
        paintFilterDropShadow(node, placed.bounds, corner)
        val shape = node.clipPathShape(placed.bounds)
        val mask = node.maskGradientCommands(placed.bounds)
        val content: DisplayListBuilder.() -> Unit = {
            if (shape != null) {
                clip(shape, nodeId = node.id) { paintNodeContent(placed, viewport) }
            } else {
                paintNodeContent(placed, viewport)
            }
        }
        if (mask.isNotEmpty()) {
            mask(mask, nodeId = node.id) { content() }
        } else {
            content()
        }
    }

    private fun DisplayListBuilder.paintNodeContent(placed: PlacedNode, viewport: Bounds) {
        val node = placed.node
        val bounds = placed.bounds
        val corner = node.style.cornerRadius ?: defaultCorner(node)
        val color = node.style.background?.toArgb() ?: defaultBackground(node)
        val background = node.nodeBackground()

        // Shadow, background color and layers, border — then content.
        // `background-clip: text` collects the content first so the
        // stack can mask to its glyphs (see Background.kt).
        paintChromeWithBackground(
            placed = placed,
            corner = corner,
            color = color,
            background = background,
            viewport = viewport,
            density = layoutEngine.density,
            fontScale = layoutEngine.fontScale,
            paintShadow = true,
        ) {
            // List marker (`::marker`): chrome, not a kind painter — an
            // `li` reshaped by `display` keeps its marker, and layout
            // reserved the box it paints in (see PseudoElements.kt).
            paintMarker(node, bounds, theme, layoutEngine.textMeasurer)

            val painter = painters.painterFor(node)
            when {
                painter != null -> painter.paint(
                    PaintScope(this, node, bounds, theme, layoutEngine.textMeasurer),
                )
                placeholderUnknown && placed.children.isEmpty() && !isSilentKind(node) ->
                    paintPlaceholder(node, bounds)
                else -> Unit
            }

            // Children paint through the scroll rules (overflow clip,
            // declared offset, sticky, scrollbars); a node with no
            // scroll state keeps the historical clip behavior exactly.
            // See Scroll.kt.
            paintChildrenWithScroll(
                placed,
                corner,
                color != null || background?.paintsLayer == true,
                theme,
                layoutEngine.density,
                layoutEngine.fontScale,
            ) { child -> paintNode(child, viewport) }
        }
    }

    private fun DisplayListBuilder.paintPlaceholder(node: UiNode, bounds: Bounds) {
        if (bounds.width <= 0.0 || bounds.height <= 0.0) return
        roundRect(
            bounds,
            radius = 4.0,
            fill = theme.track.multipliedAlpha(0.5),
            stroke = Stroke(theme.outline, 1.0),
            nodeId = node.id,
        )
        text(
            text = node.kind.id,
            bounds = bounds,
            paint = TextPaint(color = theme.muted, fontSize = 11.0, align = TextAlign.Center),
            nodeId = node.id,
        )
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

/** Default painters for the shared content/control kinds. */
internal object DefaultPainters {
    val all: Map<NodeKind, NodePainter> = mapOf(
        NodeKinds.Text to NodePainter { scope ->
            val text = scope.node.textContent() ?: return@NodePainter
            scope.out.styledText(
                node = scope.node,
                text = text,
                bounds = scope.contentBounds,
                paint = scope.textPaint(scope.theme.onSurface),
                measurer = scope.textMeasurer,
                segments = setOf(
                    PseudoSegment.FirstLetter,
                    PseudoSegment.FirstLine,
                    PseudoSegment.Selection,
                ),
            )
        },
        NodeKinds.Image to NodePainter { scope ->
            val (positionX, positionY) = objectPosition(scope.node)
            scope.out.add(
                PaintCommand.Image(
                    source = imageSource(scope.node),
                    bounds = scope.contentBounds,
                    contentScale = contentScale(scope.node),
                    alpha = scope.node.propDp("alpha")?.coerceIn(0.0, 1.0) ?: 1.0,
                    cornerRadius = scope.node.style.cornerRadius ?: 0.0,
                    nodeId = scope.node.id,
                    objectPositionX = positionX,
                    objectPositionY = positionY,
                ),
            )
        },
        NodeKinds.Icon to NodePainter { scope ->
            val bounds = scope.contentBounds
            val tint = scope.node.propColor("color") ?: scope.node.propColor("tint") ?: scope.theme.muted
            val name = scope.node.propString("name") ?: scope.node.props.ref("src")?.name
                ?: scope.node.semantics.label ?: "?"
            scope.out.circle(
                center = Point(bounds.centerX, bounds.centerY),
                radius = min(bounds.width, bounds.height) / 2,
                fill = tint.multipliedAlpha(0.15),
                stroke = Stroke(tint, 1.0),
                nodeId = scope.node.id,
            )
            scope.out.text(
                text = name.take(1).uppercase(),
                bounds = bounds,
                paint = TextPaint(
                    color = tint,
                    fontSize = min(bounds.width, bounds.height) * 0.5,
                    bold = true,
                    align = TextAlign.Center,
                ),
                nodeId = scope.node.id,
            )
        },
        NodeKinds.Button to NodePainter { scope ->
            val node = scope.node
            if (node.style.background == null) {
                val fill = if (node.semantics.disabled) {
                    scope.theme.track
                } else {
                    node.propColor("color") ?: scope.theme.primary
                }
                scope.out.roundRect(
                    bounds = scope.bounds,
                    radius = node.style.cornerRadius ?: min(20.0, scope.bounds.height / 2),
                    fill = fill,
                    nodeId = node.id,
                )
            }
            val label = node.textContent()
            if (label != null && node.children.isEmpty()) {
                scope.out.styledText(
                    node = node,
                    text = label,
                    bounds = scope.contentBounds,
                    paint = scope.textPaint(
                        if (node.semantics.disabled) scope.theme.muted else scope.theme.onPrimary,
                    ).copy(align = TextAlign.Center, bold = node.propBool("bold") ?: true),
                    measurer = scope.textMeasurer,
                    segments = setOf(PseudoSegment.Selection),
                )
            }
        },
        NodeKinds.Chip to NodePainter { scope ->
            val node = scope.node
            if (node.style.background == null) {
                scope.out.roundRect(
                    bounds = scope.bounds,
                    radius = node.style.cornerRadius ?: scope.bounds.height / 2,
                    stroke = Stroke(scope.theme.outline, 1.0),
                    nodeId = node.id,
                )
            }
            val label = node.textContent()
            if (label != null && node.children.isEmpty()) {
                scope.out.styledText(
                    node = node,
                    text = label,
                    bounds = scope.contentBounds,
                    paint = scope.textPaint(scope.theme.onSurface).copy(align = TextAlign.Center),
                    measurer = scope.textMeasurer,
                    segments = setOf(PseudoSegment.Selection),
                )
            }
        },
        NodeKinds.TextField to NodePainter { scope ->
            val node = scope.node
            val bounds = scope.bounds
            val error = node.propBool("error") ?: false
            if (node.style.border == null) {
                scope.out.roundRect(
                    bounds = bounds,
                    radius = node.style.cornerRadius ?: 4.0,
                    stroke = Stroke(if (error) scope.theme.error else scope.theme.outline, 1.0),
                    nodeId = node.id,
                )
            }
            val value = node.propString("text", "value")
            val hint = node.propString("hint", "placeholder", "label")
            val textBounds = Bounds(bounds.x + 16.0, bounds.y, maxOf(0.0, bounds.width - 32.0), bounds.height)
            when {
                !value.isNullOrEmpty() -> scope.out.styledText(
                    node = node,
                    text = value,
                    bounds = textBounds,
                    paint = scope.textPaint(scope.theme.onSurface),
                    measurer = scope.textMeasurer,
                    segments = setOf(PseudoSegment.Selection),
                )
                !hint.isNullOrEmpty() -> scope.out.placeholderText(
                    node = node,
                    hint = hint,
                    bounds = textBounds,
                    base = scope.textPaint(scope.theme.muted),
                )
                else -> Unit
            }
        },
        NodeKinds.Checkbox to NodePainter { scope ->
            val bounds = scope.contentBounds
            val size = min(bounds.width, bounds.height) * 0.75
            val box = Bounds(bounds.centerX - size / 2, bounds.centerY - size / 2, size, size)
            val checked = scope.node.propBool("checked") ?: false
            val color = if (scope.node.semantics.disabled) {
                scope.theme.muted
            } else {
                scope.node.propColor("accentColor") ?: scope.theme.primary
            }
            scope.out.roundRect(
                bounds = box,
                radius = 2.0,
                fill = if (checked) color else null,
                stroke = if (checked) null else Stroke(scope.theme.muted, 2.0),
                nodeId = scope.node.id,
            )
            if (checked) {
                val check = Stroke(scope.theme.onPrimary, 2.0, StrokeCap.Round, StrokeJoin.Round)
                scope.out.line(
                    Point(box.x + size * 0.22, box.y + size * 0.52),
                    Point(box.x + size * 0.42, box.y + size * 0.72),
                    check,
                    scope.node.id,
                )
                scope.out.line(
                    Point(box.x + size * 0.42, box.y + size * 0.72),
                    Point(box.x + size * 0.78, box.y + size * 0.30),
                    check,
                    scope.node.id,
                )
            }
        },
        NodeKinds.Radio to NodePainter { scope ->
            val bounds = scope.contentBounds
            val radius = min(bounds.width, bounds.height) * 0.375
            val center = Point(bounds.centerX, bounds.centerY)
            val checked = scope.node.propBool("checked") ?: false
            val color = if (scope.node.semantics.disabled) {
                scope.theme.muted
            } else {
                scope.node.propColor("accentColor") ?: scope.theme.primary
            }
            scope.out.circle(
                center = center,
                radius = radius,
                stroke = Stroke(if (checked) color else scope.theme.muted, 2.0),
                nodeId = scope.node.id,
            )
            if (checked) {
                scope.out.circle(center, radius * 0.55, fill = color, nodeId = scope.node.id)
            }
        },
        NodeKinds.Switch to NodePainter { scope ->
            val bounds = scope.contentBounds
            val checked = scope.node.propBool("checked") ?: false
            val trackColor = when {
                scope.node.semantics.disabled -> scope.theme.track
                checked -> scope.node.propColor("accentColor") ?: scope.theme.primary
                else -> scope.theme.track
            }
            scope.out.roundRect(
                bounds = bounds,
                radius = bounds.height / 2,
                fill = trackColor,
                stroke = if (checked) null else Stroke(scope.theme.outline, 1.0),
                nodeId = scope.node.id,
            )
            val thumbRadius = bounds.height * 0.32
            val thumbCenterX = if (checked) {
                bounds.right - bounds.height / 2
            } else {
                bounds.x + bounds.height / 2
            }
            scope.out.circle(
                center = Point(thumbCenterX, bounds.centerY),
                radius = thumbRadius,
                fill = if (checked) scope.theme.onPrimary else scope.theme.outline,
                nodeId = scope.node.id,
            )
        },
        NodeKinds.Slider to NodePainter { scope ->
            val bounds = scope.contentBounds
            val fraction = (scope.node.propDp("progress", "value") ?: 0.0).coerceIn(0.0, 1.0)
            val centerY = bounds.centerY
            val track = Stroke(scope.theme.track, 4.0, StrokeCap.Round)
            scope.out.line(Point(bounds.x, centerY), Point(bounds.right, centerY), track, scope.node.id)
            val thumbX = bounds.x + bounds.width * fraction
            if (fraction > 0.0) {
                scope.out.line(
                    Point(bounds.x, centerY),
                    Point(thumbX, centerY),
                    Stroke(scope.node.propColor("accentColor") ?: scope.theme.primary, 4.0, StrokeCap.Round),
                    scope.node.id,
                )
            }
            scope.out.circle(
                Point(thumbX, centerY),
                10.0,
                fill =
                scope.node.propColor("accentColor") ?: scope.theme.primary,
                nodeId = scope.node.id,
            )
        },
        NodeKinds.Progress to NodePainter { scope ->
            val bounds = scope.contentBounds
            val fraction = scope.node.propDp("progress")?.coerceIn(0.0, 1.0)
            if (scope.node.propEnum("type") == "circular") {
                val center = Point(bounds.centerX, bounds.centerY)
                val radius = min(bounds.width, bounds.height) / 2 - 2.0
                scope.out.circle(center, radius, stroke = Stroke(scope.theme.track, 4.0), nodeId = scope.node.id)
                if (fraction != null) {
                    // No arc command in the display list: a filled inner disc
                    // scaled by progress plus the percentage reads honestly.
                    scope.out.circle(
                        center,
                        radius * fraction,
                        fill = (scope.node.propColor("accentColor") ?: scope.theme.primary).multipliedAlpha(0.35),
                        nodeId = scope.node.id,
                    )
                    scope.out.text(
                        text = "${(fraction * 100).toInt()}%",
                        bounds = bounds,
                        paint = TextPaint(
                            color = scope.theme.onSurface,
                            fontSize = 11.0,
                            align = TextAlign.Center,
                        ),
                        nodeId = scope.node.id,
                    )
                }
            } else {
                scope.out.roundRect(
                    bounds,
                    radius = bounds.height / 2,
                    fill = scope.theme.track,
                    nodeId = scope.node.id,
                )
                val fillWidth = bounds.width * (fraction ?: 0.35) // indeterminate: partial bar
                if (fillWidth > 0.0) {
                    scope.out.roundRect(
                        Bounds(bounds.x, bounds.y, fillWidth, bounds.height),
                        radius = bounds.height / 2,
                        fill = scope.node.propColor("accentColor") ?: scope.theme.primary,
                        nodeId = scope.node.id,
                    )
                }
            }
        },
        NodeKinds.Divider to NodePainter { scope ->
            val bounds = scope.bounds
            val color = scope.node.propColor("color") ?: scope.theme.outline.multipliedAlpha(0.5)
            if (scope.node.propEnum("orientation") == "vertical") {
                scope.out.line(
                    Point(bounds.centerX, bounds.y),
                    Point(bounds.centerX, bounds.bottom),
                    Stroke(color, 1.0),
                    scope.node.id,
                )
            } else {
                scope.out.line(
                    Point(bounds.x, bounds.centerY),
                    Point(bounds.right, bounds.centerY),
                    Stroke(color, 1.0),
                    scope.node.id,
                )
            }
        },
        NodeKinds.Tab to NodePainter { scope ->
            val selected = scope.node.propBool("selected") ?: false
            val label = scope.node.textContent()
            if (label != null && scope.node.children.isEmpty()) {
                scope.out.styledText(
                    node = scope.node,
                    text = label,
                    bounds = scope.contentBounds,
                    paint = scope.textPaint(
                        if (selected) scope.theme.primary else scope.theme.muted,
                    ).copy(align = TextAlign.Center, bold = selected),
                    measurer = scope.textMeasurer,
                    segments = setOf(PseudoSegment.Selection),
                )
            }
            if (selected) {
                scope.out.line(
                    Point(scope.bounds.x + 12.0, scope.bounds.bottom - 1.0),
                    Point(scope.bounds.right - 12.0, scope.bounds.bottom - 1.0),
                    Stroke(scope.theme.primary, 2.0),
                    scope.node.id,
                )
            }
        },
        NodeKinds.TopBar to NodePainter { scope ->
            val title = scope.node.textContent()
            if (title != null && scope.node.children.isEmpty()) {
                scope.out.styledText(
                    node = scope.node,
                    text = title,
                    bounds = Bounds(
                        scope.bounds.x + 16.0,
                        scope.bounds.y,
                        maxOf(0.0, scope.bounds.width - 32.0),
                        scope.bounds.height,
                    ),
                    paint = scope.textPaint(scope.theme.onSurface, defaultSize = 20.0),
                    measurer = scope.textMeasurer,
                    segments = setOf(PseudoSegment.Selection),
                )
            }
        },
    )

    private fun imageSource(node: UiNode): ImageSource {
        node.props.ref("src")?.let { return ImageSource.Resource(it.kind.id, it.name) }
        node.propString("src", "url")?.let { src ->
            return if (src.startsWith("http://") || src.startsWith("https://") || src.startsWith("file:")) {
                ImageSource.Url(src)
            } else {
                ImageSource.Resource("drawable", src)
            }
        }
        (node.props["src"] as? PropValue.Ref)?.let { return ImageSource.Resource(it.kind.id, it.name) }
        return ImageSource.Placeholder(node.semantics.label ?: node.id ?: "image")
    }

    /**
     * CSS `object-position` keyword fractions from the `objectPosition`
     * enum (`RightBottom`, `Left`, …); percentages were folded into the
     * enum name by the frontend and cannot be recovered, so they read
     * as center — declared, like the placeholder surface itself.
     */
    private fun objectPosition(node: UiNode): Pair<Double, Double> {
        val keyword = node.propEnum("objectPosition") ?: return 0.5 to 0.5
        val x = when {
            "left" in keyword -> 0.0
            "right" in keyword -> 1.0
            else -> 0.5
        }
        val y = when {
            "top" in keyword -> 0.0
            "bottom" in keyword -> 1.0
            else -> 0.5
        }
        return x to y
    }

    private fun contentScale(node: UiNode): ContentScale = when (node.propEnum("contentScale")) {
        "crop" -> ContentScale.Crop
        "stretch", "fillbounds" -> ContentScale.Stretch
        "inside" -> ContentScale.Inside
        "none" -> ContentScale.None
        else -> ContentScale.Fit
    }
}
