package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds

/**
 * The display list: an immutable, ordered tree of paint commands in dp.
 *
 * Layout produces bounds, paint produces this list, and a surface (software
 * rasterizer, Skia, PNG export, snapshot diff) consumes it without knowing
 * anything about nodes or frontends. Nesting ([Group], [Clip], [Transform])
 * is structural rather than save/restore pairs, so a malformed list —
 * unbalanced state — cannot be constructed.
 *
 * Every command may carry the [PaintCommand.nodeId] of the IR node that
 * produced it, which is how inspectors and hot reload map pixels back to
 * source. Commands paint in list order (painter's algorithm).
 */
public sealed interface PaintCommand {
    public val nodeId: String?

    /** Filled and/or stroked rectangle. At least one of [fill]/[stroke] is normally set. */
    public data class Rect(
        public val bounds: Bounds,
        public val fill: Argb? = null,
        public val stroke: Stroke? = null,
        override val nodeId: String? = null,
    ) : PaintCommand

    /** Rectangle with a uniform corner radius (clamped to half the smaller side by surfaces). */
    public data class RoundRect(
        public val bounds: Bounds,
        public val cornerRadius: Double,
        public val fill: Argb? = null,
        public val stroke: Stroke? = null,
        override val nodeId: String? = null,
    ) : PaintCommand {
        init {
            require(cornerRadius >= 0.0) { "cornerRadius must be >= 0" }
        }
    }

    public data class Circle(
        public val center: Point,
        public val radius: Double,
        public val fill: Argb? = null,
        public val stroke: Stroke? = null,
        override val nodeId: String? = null,
    ) : PaintCommand {
        init {
            require(radius >= 0.0) { "radius must be >= 0" }
        }

        public val bounds: Bounds
            get() = Bounds(center.x - radius, center.y - radius, radius * 2, radius * 2)
    }

    public data class Line(
        public val from: Point,
        public val to: Point,
        public val stroke: Stroke,
        override val nodeId: String? = null,
    ) : PaintCommand

    /**
     * A text block laid out inside [bounds]. The surface wraps to the bounds
     * width, honors [TextPaint.maxLines] and ellipsizes when asked, and
     * shifts the first line by [TextPaint.firstLineIndent] (the bounds
     * already include that indent, so the first line wraps narrower);
     * the deterministic [TextMeasurer] used at layout time implements the
     * same rules so measured and painted sizes agree.
     */
    public data class Text(
        public val text: String,
        public val bounds: Bounds,
        public val paint: TextPaint = TextPaint(),
        override val nodeId: String? = null,
    ) : PaintCommand

    /** An image reference fitted into [bounds]; decoding is the surface's job. */
    public data class Image(
        public val source: ImageSource,
        public val bounds: Bounds,
        public val contentScale: ContentScale = ContentScale.Fit,
        public val alpha: Double = 1.0,
        public val cornerRadius: Double = 0.0,
        override val nodeId: String? = null,
    ) : PaintCommand {
        init {
            require(alpha in 0.0..1.0) { "alpha must be in 0..1" }
            require(cornerRadius >= 0.0) { "cornerRadius must be >= 0" }
        }
    }

    /**
     * Paints [commands] clipped to [shape], already resolved to dp
     * coordinates (CSS `clip-path` basic shapes and the historical
     * rounded-bounds overflow clip share this command). [bounds] and
     * [cornerRadius] are the shape's axis-aligned hull and its uniform
     * corner radius (0 when the shape is not a uniformly rounded rect),
     * kept for surfaces and inspectors that only read rectangles.
     */
    public data class Clip(
        public val shape: ClipShape,
        public val commands: List<PaintCommand>,
        override val nodeId: String? = null,
    ) : PaintCommand {
        /** The historical rounded-bounds clip, as a [ClipShape.RoundedRect]. */
        public constructor(
            bounds: Bounds,
            cornerRadius: Double = 0.0,
            commands: List<PaintCommand>,
            nodeId: String? = null,
        ) : this(ClipShape.RoundedRect(bounds, CornerRadii.uniform(cornerRadius)), commands, nodeId)

        public val bounds: Bounds get() = shape.bounds

        public val cornerRadius: Double get() = shape.uniformCornerRadius
    }

    /** Paints [commands] under [affine]. */
    public data class Transform(
        public val affine: Affine,
        public val commands: List<PaintCommand>,
        override val nodeId: String? = null,
    ) : PaintCommand

    /**
     * Paints [commands] as one layer: group [alpha] (0.0–1.0), CSS
     * `mix-blend-mode` [blendMode] against the backdrop already painted
     * beneath the layer, and CSS `isolation` — [Isolation.Isolate]
     * forces the layer even at alpha 1 / [BlendMode.Normal] so descendant
     * blend modes composite against this group only, never against
     * content outside it. A surface without a blend primitive for a
     * mode must say so in its own docs instead of silently painting
     * [BlendMode.Normal] as if it were the requested mode.
     */
    public data class Group(
        public val commands: List<PaintCommand>,
        public val alpha: Double = 1.0,
        public val blendMode: BlendMode = BlendMode.Normal,
        public val isolation: Isolation = Isolation.Auto,
        override val nodeId: String? = null,
    ) : PaintCommand {
        init {
            require(alpha in 0.0..1.0) { "alpha must be in 0..1" }
        }
    }
}

/**
 * CSS `mix-blend-mode` values, as a render-owned enum so surfaces map
 * from one vocabulary instead of re-parsing frontend spellings.
 * [PlusDarker]/[PlusLighter] are the Compositing 2 additions; a surface
 * whose blend primitive lacks one declares that limit (the Compose app
 * maps [PlusLighter] to its `Plus` and has no [PlusDarker]).
 */
public enum class BlendMode {
    Normal,
    Multiply,
    Screen,
    Overlay,
    Darken,
    Lighten,
    ColorDodge,
    ColorBurn,
    HardLight,
    SoftLight,
    Difference,
    Exclusion,
    Hue,
    Saturation,
    Color,
    Luminosity,
    PlusDarker,
    PlusLighter,
}

/** CSS `isolation`: [Isolate] forms an isolated group for descendant blending. */
public enum class Isolation { Auto, Isolate }

/** One corner radius in dp; [y] differs from [x] only for elliptical corners (`round r / r`). */
public data class ClipCornerRadius(public val x: Double, public val y: Double = x) {
    init {
        require(x >= 0.0 && y >= 0.0) { "corner radius must be >= 0" }
    }

    public companion object {
        public val ZERO: ClipCornerRadius = ClipCornerRadius(0.0)
    }
}

/** The four corner radii of a rect-like [ClipShape], CSS order (TL, TR, BR, BL). */
public data class CornerRadii(
    public val topLeft: ClipCornerRadius = ClipCornerRadius.ZERO,
    public val topRight: ClipCornerRadius = ClipCornerRadius.ZERO,
    public val bottomRight: ClipCornerRadius = ClipCornerRadius.ZERO,
    public val bottomLeft: ClipCornerRadius = ClipCornerRadius.ZERO,
) {
    /** The shared radius when all four corners are equal circles, else 0. */
    public val uniform: Double
        get() = if (
            topLeft == topRight && topLeft == bottomRight && topLeft == bottomLeft && topLeft.x == topLeft.y
        ) {
            topLeft.x
        } else {
            0.0
        }

    public companion object {
        public val ZERO: CornerRadii = CornerRadii()

        public fun uniform(radius: Double): CornerRadii {
            val corner = ClipCornerRadius(radius)
            return CornerRadii(corner, corner, corner, corner)
        }
    }
}

/**
 * A clip region resolved to dp coordinates in viewport space. The
 * rect-like variants keep their CSS provenance ([Inset]/[Rect]/[Xywh]
 * are all a bounds plus corner radii once resolved, but a dump or test
 * can still tell which function produced them); [RoundedRect] is the
 * historical overflow/rounded-corner clip. CSS `clip-path: path()` and
 * `url()` have no variant on purpose: the renderer cannot resolve SVG
 * path data or an external clip reference, so it emits no clip at all
 * for them (declared degradation, never a fake rectangle).
 */
public sealed interface ClipShape {
    /** Axis-aligned hull of the shape, dp. */
    public val bounds: Bounds

    /** Uniform corner radius for rect-like shapes; 0 for the rest. */
    public val uniformCornerRadius: Double get() = 0.0

    /** Rounded rectangle: the overflow / rounded-corner clip. */
    public data class RoundedRect(
        override val bounds: Bounds,
        public val cornerRadii: CornerRadii = CornerRadii.ZERO,
    ) : ClipShape {
        override val uniformCornerRadius: Double get() = cornerRadii.uniform
    }

    /** CSS `inset(...)` resolved against the node's border box. */
    public data class Inset(override val bounds: Bounds, public val cornerRadii: CornerRadii = CornerRadii.ZERO) :
        ClipShape {
        override val uniformCornerRadius: Double get() = cornerRadii.uniform
    }

    /** CSS `rect(...)` resolved against the node's border box. */
    public data class Rect(override val bounds: Bounds, public val cornerRadii: CornerRadii = CornerRadii.ZERO) :
        ClipShape {
        override val uniformCornerRadius: Double get() = cornerRadii.uniform
    }

    /** CSS `xywh(...)` resolved against the node's border box. */
    public data class Xywh(override val bounds: Bounds, public val cornerRadii: CornerRadii = CornerRadii.ZERO) :
        ClipShape {
        override val uniformCornerRadius: Double get() = cornerRadii.uniform
    }

    /** CSS `circle(...)`: [center] and [radius] in dp. */
    public data class Circle(public val center: Point, public val radius: Double) : ClipShape {
        init {
            require(radius >= 0.0) { "radius must be >= 0" }
        }

        override val bounds: Bounds
            get() = Bounds(center.x - radius, center.y - radius, radius * 2, radius * 2)
    }

    /** CSS `ellipse(...)`: [center] and both radii in dp. */
    public data class Ellipse(public val center: Point, public val radiusX: Double, public val radiusY: Double) :
        ClipShape {
        init {
            require(radiusX >= 0.0 && radiusY >= 0.0) { "radii must be >= 0" }
        }

        override val bounds: Bounds
            get() = Bounds(center.x - radiusX, center.y - radiusY, radiusX * 2, radiusY * 2)
    }

    /** CSS `polygon(...)`: [points] in dp, [evenOdd] for the `evenodd` fill rule. */
    public data class Polygon(public val points: List<Point>, public val evenOdd: Boolean = false) : ClipShape {
        init {
            require(points.size >= 3) { "polygon needs at least 3 points" }
        }

        override val bounds: Bounds
            get() {
                val minX = points.minOf { it.x }
                val maxX = points.maxOf { it.x }
                val minY = points.minOf { it.y }
                val maxY = points.maxOf { it.y }
                return Bounds(minX, minY, maxX - minX, maxY - minY)
            }
    }
}

/** Stroke paint for outlines and lines. Widths are dp. */
public data class Stroke(
    public val color: Argb,
    public val width: Double = 1.0,
    public val cap: StrokeCap = StrokeCap.Butt,
    public val join: StrokeJoin = StrokeJoin.Miter,
) {
    init {
        require(width >= 0.0) { "stroke width must be >= 0" }
    }
}

public enum class StrokeCap { Butt, Round, Square }

public enum class StrokeJoin { Miter, Round, Bevel }

/** Text paint: size in sp-equivalent dp (fontScale already applied by layout). */
public data class TextPaint(
    public val color: Argb = Argb.BLACK,
    public val fontSize: Double = 14.0,
    public val bold: Boolean = false,
    public val italic: Boolean = false,
    public val align: TextAlign = TextAlign.Start,
    public val maxLines: Int = Int.MAX_VALUE,
    public val ellipsis: Boolean = false,
    public val lineHeight: Double = 0.0,
    /** Extra advance between glyphs, in sp-equivalent dp (Material letter spacing). */
    public val letterSpacing: Double = 0.0,
    /** CSS white-space processing the measurer applies when wrapping. */
    public val whiteSpace: WhiteSpace = WhiteSpace.Normal,
    /** Extra advance per space glyph (CSS `word-spacing`), dp. */
    public val wordSpacing: Double = 0.0,
    /** CSS `word-break: break-all` / `overflow-wrap: anywhere`: fill lines inside words. */
    public val breakAll: Boolean = false,
    /**
     * CSS `text-indent` in dp: the first line starts this far from the
     * inline-start edge (negative = hanging indent, first line wider
     * than the rest) and wraps against the width that remains. Only the
     * first line of the block; later lines and later paragraphs are
     * flush. The measured width includes a positive indent.
     */
    public val firstLineIndent: Double = 0.0,
    /**
     * CSS `text-align-last`: alignment of the last line (and of a line
     * before a forced break) when it differs from [align]; null means
     * `auto`, i.e. [align] applies to every line. Inline-flow layout
     * honors it for line boxes; a text surface may apply it to the
     * block's own last line.
     */
    public val alignLast: TextAlign? = null,
    /** CSS `hyphens`: soft-hyphen break opportunities; see [Hyphens]. */
    public val hyphens: Hyphens = Hyphens.Manual,
) {
    init {
        require(fontSize > 0.0) { "fontSize must be > 0" }
        require(maxLines >= 1) { "maxLines must be >= 1" }
    }

    /** Explicit line height, or the conventional 1.25× font size. */
    public val effectiveLineHeight: Double get() = if (lineHeight > 0.0) lineHeight else fontSize * 1.25
}

public enum class TextAlign { Start, Center, End }

/** CSS `white-space` modes, as far as wrapping/measurement care. */
public enum class WhiteSpace { Normal, NoWrap, Pre, PreWrap, PreLine, BreakSpaces }

/**
 * CSS `hyphens`, as far as the deterministic measurer can honor it:
 * [Manual] breaks at soft hyphens (U+00AD) only, [None] never breaks
 * there (the soft hyphen glyph is not rendered either way unless a
 * break lands on it, where it paints as `-`), and [Auto] behaves as
 * [Manual] because no hyphenation dictionary ships with the preview —
 * declared, so `auto` never invents break points inside a word.
 */
public enum class Hyphens { None, Manual, Auto }

/** Where an [PaintCommand.Image] gets its pixels. */
public sealed interface ImageSource {
    /** A frontend resource reference, e.g. drawable `hero` (`@drawable/hero`). */
    public data class Resource(public val kind: String, public val name: String) : ImageSource

    /** A remote or file URL the surface may load. */
    public data class Url(public val url: String) : ImageSource

    /** No pixels available: surfaces draw a placeholder of [label]. */
    public data class Placeholder(public val label: String) : ImageSource
}

public enum class ContentScale { Fit, Crop, Stretch, Inside, None }

/**
 * A finished display list for one viewport, plus the laid-out bounds of
 * every node that declared an id — the two artifacts a preview surface and
 * an inspector need, produced together so they can never disagree.
 */
public class DisplayList(
    commands: List<PaintCommand>,
    public val viewport: Size,
    public val boundsByNodeId: Map<String, Bounds> = emptyMap(),
) {
    public val commands: List<PaintCommand> = commands.toList()

    /** Every command in paint order, depth-first, wrappers included. */
    public fun walk(): Sequence<PaintCommand> = sequence {
        suspend fun SequenceScope<PaintCommand>.visit(command: PaintCommand) {
            yield(command)
            when (command) {
                is PaintCommand.Clip -> command.commands.forEach { visit(it) }
                is PaintCommand.Transform -> command.commands.forEach { visit(it) }
                is PaintCommand.Group -> command.commands.forEach { visit(it) }
                else -> Unit
            }
        }
        for (command in commands) visit(command)
    }

    /** Total command count including nested wrappers. */
    public val commandCount: Int get() = walk().count()

    /** Commands produced by the node with [nodeId], in paint order. */
    public fun commandsForNode(nodeId: String): List<PaintCommand> = walk().filter { it.nodeId == nodeId }.toList()

    /** Bounds of the node with [nodeId], or null when it declared none / is absent. */
    public fun boundsOf(nodeId: String): Bounds? = boundsByNodeId[nodeId]

    public companion object {
        public fun empty(viewport: Size): DisplayList = DisplayList(emptyList(), viewport)
    }
}

@DslMarker
public annotation class PaintDsl

/**
 * Builder DSL for display lists — the repetitive append/wrap bookkeeping
 * lives here once, so node painters (default or custom) read as a list of
 * shapes:
 *
 * ```
 * val list = displayList(viewport) {
 *     roundRect(bounds, radius = 12.0, fill = surface, nodeId = "card")
 *     group(alpha = 0.5) { text("Hola", textBounds) }
 *     clip(bounds, radius = 12.0) { image(source, imageBounds) }
 * }
 * ```
 * Empty groups/clips/transforms and identity transforms are dropped, so
 * painters never have to guard against emitting no-ops.
 */
public fun displayList(
    viewport: Size,
    boundsByNodeId: Map<String, Bounds> = emptyMap(),
    block: DisplayListBuilder.() -> Unit,
): DisplayList = DisplayList(DisplayListBuilder().apply(block).build(), viewport, boundsByNodeId)

@PaintDsl
public class DisplayListBuilder internal constructor() {
    private val commands: MutableList<PaintCommand> = mutableListOf()

    internal fun build(): List<PaintCommand> = commands.toList()

    public fun add(command: PaintCommand) {
        commands += command
    }

    public fun addAll(commands: Iterable<PaintCommand>) {
        this.commands += commands
    }

    public fun rect(bounds: Bounds, fill: Argb? = null, stroke: Stroke? = null, nodeId: String? = null) {
        if (fill != null || stroke != null) add(PaintCommand.Rect(bounds, fill, stroke, nodeId))
    }

    public fun roundRect(
        bounds: Bounds,
        radius: Double,
        fill: Argb? = null,
        stroke: Stroke? = null,
        nodeId: String? = null,
    ) {
        if (fill == null && stroke == null) return
        if (radius <= 0.0) {
            add(PaintCommand.Rect(bounds, fill, stroke, nodeId))
        } else {
            add(PaintCommand.RoundRect(bounds, radius, fill, stroke, nodeId))
        }
    }

    public fun circle(
        center: Point,
        radius: Double,
        fill: Argb? = null,
        stroke: Stroke? = null,
        nodeId: String? = null,
    ) {
        if (fill != null || stroke != null) add(PaintCommand.Circle(center, radius, fill, stroke, nodeId))
    }

    public fun line(from: Point, to: Point, stroke: Stroke, nodeId: String? = null) {
        add(PaintCommand.Line(from, to, stroke, nodeId))
    }

    public fun text(text: String, bounds: Bounds, paint: TextPaint = TextPaint(), nodeId: String? = null) {
        if (text.isNotEmpty()) add(PaintCommand.Text(text, bounds, paint, nodeId))
    }

    public fun image(
        source: ImageSource,
        bounds: Bounds,
        contentScale: ContentScale = ContentScale.Fit,
        alpha: Double = 1.0,
        cornerRadius: Double = 0.0,
        nodeId: String? = null,
    ) {
        add(PaintCommand.Image(source, bounds, contentScale, alpha, cornerRadius, nodeId))
    }

    public fun group(
        alpha: Double = 1.0,
        blendMode: BlendMode = BlendMode.Normal,
        isolation: Isolation = Isolation.Auto,
        nodeId: String? = null,
        block: DisplayListBuilder.() -> Unit,
    ) {
        val inner = DisplayListBuilder().apply(block).build()
        val plain = alpha == 1.0 && blendMode == BlendMode.Normal && isolation == Isolation.Auto
        when {
            inner.isEmpty() -> Unit
            plain && nodeId == null -> addAll(inner)
            else -> add(PaintCommand.Group(inner, alpha, blendMode, isolation, nodeId))
        }
    }

    public fun clip(
        bounds: Bounds,
        cornerRadius: Double = 0.0,
        nodeId: String? = null,
        block: DisplayListBuilder.() -> Unit,
    ) {
        clip(ClipShape.RoundedRect(bounds, CornerRadii.uniform(cornerRadius)), nodeId, block)
    }

    public fun clip(shape: ClipShape, nodeId: String? = null, block: DisplayListBuilder.() -> Unit) {
        val inner = DisplayListBuilder().apply(block).build()
        if (inner.isNotEmpty()) add(PaintCommand.Clip(shape, inner, nodeId))
    }

    public fun transform(affine: Affine, nodeId: String? = null, block: DisplayListBuilder.() -> Unit) {
        val inner = DisplayListBuilder().apply(block).build()
        when {
            inner.isEmpty() -> Unit
            affine.isIdentity && nodeId == null -> addAll(inner)
            else -> add(PaintCommand.Transform(affine, inner, nodeId))
        }
    }
}
