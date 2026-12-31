package dev.rota.preview.engine.paint

/*
 * The display list IR (proposal 9): an immutable, ordered list of draw ops
 * that decouples the interpreters from any surface. The same list feeds the
 * software rasterizer here, a future Skia surface, the PNG exporter, the
 * matrix diff and the node cache. Ops carry an optional [DrawOp.nodeId] so
 * hot reload / inspector can map pixels back to IR nodes.
 */

public enum class TextAlign { START, CENTER, END }

public enum class FontWeight(val value: Int) {
    THIN(100),
    LIGHT(300),
    NORMAL(400),
    MEDIUM(500),
    SEMI_BOLD(600),
    BOLD(700),
    EXTRA_BOLD(800),
    BLACK(900),
}

/** Text style for [DrawOp.Text]; sizes in preview px. */
public data class TextStyle(
    public val color: ArgbColor = ArgbColor.BLACK,
    public val fontSize: Float = 14f,
    public val weight: FontWeight = FontWeight.NORMAL,
    public val italic: Boolean = false,
    public val letterSpacing: Float = 0f,
    public val lineHeight: Float = 0f,
    public val align: TextAlign = TextAlign.START,
    public val maxLines: Int = Int.MAX_VALUE,
    public val ellipsis: Boolean = false,
    public val underline: Boolean = false,
    public val strikethrough: Boolean = false,
) {
    init {
        require(fontSize > 0f) { "fontSize must be > 0" }
        require(maxLines >= 1) { "maxLines must be >= 1" }
    }

    /** Effective line height: explicit, or 1.25x font size. */
    public val effectiveLineHeight: Float get() = if (lineHeight > 0f) lineHeight else fontSize * 1.25f
    public val isBold: Boolean get() = weight.value >= FontWeight.BOLD.value
}

/** A decoded raster image the display list can blit (ARGB, row-major). */
public class RasterImage(
    public val width: Int,
    public val height: Int,
    pixels: IntArray,
) {
    public val pixels: IntArray = pixels.copyOf()

    init {
        require(width > 0 && height > 0) { "image size must be positive" }
        require(pixels.size == width * height) { "pixel count ${pixels.size} != $width x $height" }
    }

    public fun pixelAt(x: Int, y: Int): ArgbColor {
        require(x in 0 until width && y in 0 until height) { "pixel ($x,$y) outside ${width}x$height" }
        return ArgbColor(pixels[y * width + x].toLong() and 0xFFFFFFFFL)
    }

    public companion object {
        public fun solid(width: Int, height: Int, color: ArgbColor): RasterImage =
            RasterImage(width, height, IntArray(width * height) { color.packed.toInt() })

        /** Deterministic checkerboard, handy as a placeholder image. */
        public fun checkerboard(width: Int, height: Int, cell: Int, a: ArgbColor, b: ArgbColor): RasterImage {
            require(cell > 0) { "cell must be > 0" }
            val pixels = IntArray(width * height) { index ->
                val x = index % width
                val y = index / width
                val color = if ((x / cell + y / cell) % 2 == 0) a else b
                color.packed.toInt()
            }
            return RasterImage(width, height, pixels)
        }
    }
}

public enum class ImageScale { FIT, CROP, STRETCH, NONE }

public sealed interface DrawOp {
    /** Originating IR node id, when the emitter knows it. */
    public val nodeId: String?

    public data class FillRect(
        public val rect: Rect,
        public val paint: Paint,
        override val nodeId: String? = null,
    ) : DrawOp

    public data class RoundRect(
        public val rect: Rect,
        public val radii: CornerRadii,
        public val paint: Paint,
        override val nodeId: String? = null,
    ) : DrawOp

    public data class Oval(
        public val rect: Rect,
        public val paint: Paint,
        override val nodeId: String? = null,
    ) : DrawOp

    public data class Circle(
        public val center: Point,
        public val radius: Float,
        public val paint: Paint,
        override val nodeId: String? = null,
    ) : DrawOp {
        init {
            require(radius >= 0f) { "circle radius must be >= 0" }
        }
    }

    public data class Line(
        public val from: Point,
        public val to: Point,
        public val paint: Paint,
        override val nodeId: String? = null,
    ) : DrawOp

    public data class PathOp(
        public val path: Path,
        public val paint: Paint,
        override val nodeId: String? = null,
    ) : DrawOp

    /** [origin] is the top-left of the text block; wrapping uses [maxWidth]. */
    public data class Text(
        public val text: String,
        public val origin: Point,
        public val style: TextStyle,
        public val maxWidth: Float = Float.POSITIVE_INFINITY,
        override val nodeId: String? = null,
    ) : DrawOp

    public data class Image(
        public val image: RasterImage,
        public val dst: Rect,
        public val scale: ImageScale = ImageScale.FIT,
        public val alpha: Float = 1f,
        public val radii: CornerRadii = CornerRadii.SQUARE,
        override val nodeId: String? = null,
    ) : DrawOp {
        init {
            require(alpha in 0f..1f) { "image alpha must be in 0..1" }
        }
    }

    /** Pushes state (transform/alpha/clip) until the matching [Restore]. */
    public data class Save(
        public val transform: Affine = Affine.IDENTITY,
        public val alpha: Float = 1f,
        public val clipRect: Rect? = null,
        public val clipPath: Path? = null,
        public val clipRadii: CornerRadii = CornerRadii.SQUARE,
        override val nodeId: String? = null,
    ) : DrawOp {
        init {
            require(alpha in 0f..1f) { "save alpha must be in 0..1" }
        }
    }

    public data class Restore(override val nodeId: String? = null) : DrawOp

    /** Renders [ops] to an offscreen layer, blurs it, composites it back. */
    public data class BlurLayer(
        public val blur: Blur,
        public val ops: List<DrawOp>,
        override val nodeId: String? = null,
    ) : DrawOp

    /** A named group: identity for caching/diff, transparent to rendering. */
    public data class Group(
        public val id: String,
        public val ops: List<DrawOp>,
        override val nodeId: String? = null,
    ) : DrawOp
}

/** An immutable display list plus the viewport it was laid out for. */
public data class DisplayList(
    public val ops: List<DrawOp>,
    public val viewport: Size,
    public val background: ArgbColor = ArgbColor.TRANSPARENT,
) {
    /** Total ops, counting nested group/blur children recursively. */
    public fun opCount(): Int = ops.sumOf { countOp(it) }

    private fun countOp(op: DrawOp): Int = when (op) {
        is DrawOp.Group -> 1 + op.ops.sumOf { countOp(it) }
        is DrawOp.BlurLayer -> 1 + op.ops.sumOf { countOp(it) }
        else -> 1
    }

    /** Union of op bounds (text measured with the bitmap font metrics). */
    public fun contentBounds(): Rect {
        var bounds: Rect? = null
        fun visit(op: DrawOp) {
            val rect = opBounds(op)
            if (rect != null && !rect.isEmpty) {
                bounds = bounds?.union(rect) ?: rect
            }
            when (op) {
                is DrawOp.Group -> op.ops.forEach(::visit)
                is DrawOp.BlurLayer -> op.ops.forEach(::visit)
                else -> Unit
            }
        }
        ops.forEach(::visit)
        return bounds ?: Rect.EMPTY
    }

    /** Structural hash: stable across runs, used as the node-cache key. */
    public fun structuralHash(): Long {
        var hash = 1469598103934665603L
        fun mix(value: Long) {
            hash = (hash xor value) * 1099511628211L
        }
        mix(viewport.width.toBits().toLong())
        mix(viewport.height.toBits().toLong())
        mix(background.packed)
        ops.forEach { mix(opHash(it)) }
        return hash
    }

    /** Human-readable dump, one op per line, for tests and debugging. */
    public fun dump(): String {
        val out = StringBuilder()
        out.appendLine("DisplayList viewport=${viewport.width}x${viewport.height} ops=${opCount()}")
        fun visit(op: DrawOp, depth: Int) {
            out.append("  ".repeat(depth)).appendLine(describeOp(op))
            when (op) {
                is DrawOp.Group -> op.ops.forEach { visit(it, depth + 1) }
                is DrawOp.BlurLayer -> op.ops.forEach { visit(it, depth + 1) }
                else -> Unit
            }
        }
        ops.forEach { visit(it, 1) }
        return out.toString().trimEnd()
    }

    /** Ops belonging to [nodeId] (including nested), in paint order. */
    public fun opsForNode(nodeId: String): List<DrawOp> {
        val found = mutableListOf<DrawOp>()
        fun visit(op: DrawOp) {
            if (op.nodeId == nodeId) found += op
            when (op) {
                is DrawOp.Group -> op.ops.forEach(::visit)
                is DrawOp.BlurLayer -> op.ops.forEach(::visit)
                else -> Unit
            }
        }
        ops.forEach(::visit)
        return found
    }

    public companion object {
        public fun empty(viewport: Size): DisplayList = DisplayList(emptyList(), viewport)
    }
}

internal fun opBounds(op: DrawOp): Rect? = when (op) {
    is DrawOp.FillRect -> op.rect
    is DrawOp.RoundRect -> op.rect
    is DrawOp.Oval -> op.rect
    is DrawOp.Circle -> Rect.fromCenter(op.center, Size(op.radius * 2, op.radius * 2))
    is DrawOp.Line -> Rect.bounding(listOf(op.from, op.to))
    is DrawOp.PathOp -> op.path.bounds()
    is DrawOp.Text -> {
        val measured = BitmapFont.measure(op.text, op.style, op.maxWidth)
        Rect.fromOffsetSize(op.origin, measured)
    }
    is DrawOp.Image -> op.dst
    is DrawOp.Save -> op.clipRect
    is DrawOp.Restore -> null
    is DrawOp.BlurLayer -> null
    is DrawOp.Group -> null
}

internal fun opHash(op: DrawOp): Long {
    var hash = op::class.simpleName.hashCode().toLong()
    fun mix(value: Long) {
        hash = hash * 31 + value
    }
    fun mixFloat(value: Float) = mix(value.toBits().toLong())
    fun mixRect(rect: Rect) {
        mixFloat(rect.left)
        mixFloat(rect.top)
        mixFloat(rect.right)
        mixFloat(rect.bottom)
    }
    fun mixPaint(paint: Paint) {
        mix(paint.brush.hashCode().toLong())
        mix(paint.style.hashCode().toLong())
        mixFloat(paint.alpha)
        mix(paint.blendMode.ordinal.toLong())
        mix(paint.shadow?.hashCode()?.toLong() ?: 0L)
        mix(paint.blur?.hashCode()?.toLong() ?: 0L)
    }
    mix(op.nodeId?.hashCode()?.toLong() ?: 0L)
    when (op) {
        is DrawOp.FillRect -> {
            mixRect(op.rect)
            mixPaint(op.paint)
        }
        is DrawOp.RoundRect -> {
            mixRect(op.rect)
            mix(op.radii.hashCode().toLong())
            mixPaint(op.paint)
        }
        is DrawOp.Oval -> {
            mixRect(op.rect)
            mixPaint(op.paint)
        }
        is DrawOp.Circle -> {
            mixFloat(op.center.x)
            mixFloat(op.center.y)
            mixFloat(op.radius)
            mixPaint(op.paint)
        }
        is DrawOp.Line -> {
            mixFloat(op.from.x)
            mixFloat(op.from.y)
            mixFloat(op.to.x)
            mixFloat(op.to.y)
            mixPaint(op.paint)
        }
        is DrawOp.PathOp -> {
            mix(op.path.hashCode().toLong())
            mixPaint(op.paint)
        }
        is DrawOp.Text -> {
            mix(op.text.hashCode().toLong())
            mixFloat(op.origin.x)
            mixFloat(op.origin.y)
            mix(op.style.hashCode().toLong())
        }
        is DrawOp.Image -> {
            mixRect(op.dst)
            mix(op.image.width.toLong())
            mix(op.image.height.toLong())
            mix(op.image.pixels.contentHashCode().toLong())
        }
        is DrawOp.Save -> {
            mix(op.transform.hashCode().toLong())
            mixFloat(op.alpha)
            op.clipRect?.let { mixRect(it) }
        }
        is DrawOp.Restore -> Unit
        is DrawOp.BlurLayer -> {
            mix(op.blur.hashCode().toLong())
            op.ops.forEach { mix(opHash(it)) }
        }
        is DrawOp.Group -> {
            mix(op.id.hashCode().toLong())
            op.ops.forEach { mix(opHash(it)) }
        }
    }
    return hash
}

internal fun describeOp(op: DrawOp): String {
    val node = op.nodeId?.let { " node=$it" } ?: ""
    return when (op) {
        is DrawOp.FillRect -> "FillRect ${rectText(op.rect)} ${brushText(op.paint.brush)}$node"
        is DrawOp.RoundRect -> "RoundRect ${rectText(op.rect)} radii=${op.radii} ${brushText(op.paint.brush)}$node"
        is DrawOp.Oval -> "Oval ${rectText(op.rect)} ${brushText(op.paint.brush)}$node"
        is DrawOp.Circle -> "Circle c=(${op.center.x},${op.center.y}) r=${op.radius} ${brushText(op.paint.brush)}$node"
        is DrawOp.Line -> "Line ${op.from}->${op.to} ${brushText(op.paint.brush)}$node"
        is DrawOp.PathOp -> "Path segments=${op.path.segments.size} ${brushText(op.paint.brush)}$node"
        is DrawOp.Text -> "Text \"${op.text.take(32)}\" at=${op.origin} size=${op.style.fontSize}$node"
        is DrawOp.Image -> "Image ${op.image.width}x${op.image.height} -> ${rectText(op.dst)} ${op.scale}$node"
        is DrawOp.Save -> "Save transform=${op.transform} alpha=${op.alpha} clip=${op.clipRect}$node"
        is DrawOp.Restore -> "Restore$node"
        is DrawOp.BlurLayer -> "BlurLayer radius=${op.blur.radius} ops=${op.ops.size}$node"
        is DrawOp.Group -> "Group id=${op.id} ops=${op.ops.size}$node"
    }
}

private fun rectText(rect: Rect): String = "[${rect.left},${rect.top} ${rect.width}x${rect.height}]"

private fun brushText(brush: Brush): String = when (brush) {
    is Brush.Solid -> brush.color.toHexString()
    is Brush.LinearGradient -> "linearGradient(${brush.stops.stops.size} stops)"
    is Brush.RadialGradient -> "radialGradient(r=${brush.radius})"
    is Brush.SweepGradient -> "sweepGradient"
}

/** Builder DSL for display lists. */
public class DisplayListBuilder {
    private val ops = mutableListOf<DrawOp>()

    public fun add(op: DrawOp): DisplayListBuilder = apply { ops += op }

    public fun rect(rect: Rect, paint: Paint, nodeId: String? = null): DisplayListBuilder =
        add(DrawOp.FillRect(rect, paint, nodeId))

    public fun rect(rect: Rect, color: ArgbColor, nodeId: String? = null): DisplayListBuilder =
        rect(rect, Paint.solid(color), nodeId)

    public fun roundRect(
        rect: Rect,
        radii: CornerRadii,
        paint: Paint,
        nodeId: String? = null,
    ): DisplayListBuilder = add(DrawOp.RoundRect(rect, radii, paint, nodeId))

    public fun circle(center: Point, radius: Float, paint: Paint, nodeId: String? = null): DisplayListBuilder =
        add(DrawOp.Circle(center, radius, paint, nodeId))

    public fun oval(rect: Rect, paint: Paint, nodeId: String? = null): DisplayListBuilder =
        add(DrawOp.Oval(rect, paint, nodeId))

    public fun line(from: Point, to: Point, paint: Paint, nodeId: String? = null): DisplayListBuilder =
        add(DrawOp.Line(from, to, paint, nodeId))

    public fun path(path: Path, paint: Paint, nodeId: String? = null): DisplayListBuilder =
        add(DrawOp.PathOp(path, paint, nodeId))

    public fun text(
        text: String,
        origin: Point,
        style: TextStyle = TextStyle(),
        maxWidth: Float = Float.POSITIVE_INFINITY,
        nodeId: String? = null,
    ): DisplayListBuilder = add(DrawOp.Text(text, origin, style, maxWidth, nodeId))

    public fun image(
        image: RasterImage,
        dst: Rect,
        scale: ImageScale = ImageScale.FIT,
        nodeId: String? = null,
    ): DisplayListBuilder = add(DrawOp.Image(image, dst, scale, nodeId = nodeId))

    /** Balanced save/restore around [block]; restore is always emitted. */
    public fun save(
        transform: Affine = Affine.IDENTITY,
        alpha: Float = 1f,
        clipRect: Rect? = null,
        clipPath: Path? = null,
        clipRadii: CornerRadii = CornerRadii.SQUARE,
        nodeId: String? = null,
        block: DisplayListBuilder.() -> Unit,
    ): DisplayListBuilder {
        ops += DrawOp.Save(transform, alpha, clipRect, clipPath, clipRadii, nodeId)
        block()
        ops += DrawOp.Restore(nodeId)
        return this
    }

    public fun group(id: String, nodeId: String? = null, block: DisplayListBuilder.() -> Unit): DisplayListBuilder {
        val child = DisplayListBuilder().apply(block)
        ops += DrawOp.Group(id, child.ops.toList(), nodeId)
        return this
    }

    public fun blurLayer(blur: Blur, nodeId: String? = null, block: DisplayListBuilder.() -> Unit): DisplayListBuilder {
        val child = DisplayListBuilder().apply(block)
        ops += DrawOp.BlurLayer(blur, child.ops.toList(), nodeId)
        return this
    }

    public fun build(viewport: Size, background: ArgbColor = ArgbColor.TRANSPARENT): DisplayList =
        DisplayList(ops.toList(), viewport, background)

    public fun ops(): List<DrawOp> = ops.toList()
}

/** DSL entry point: `displayList(Size(360f, 640f)) { rect(...); text(...) }`. */
public fun displayList(
    viewport: Size,
    background: ArgbColor = ArgbColor.TRANSPARENT,
    block: DisplayListBuilder.() -> Unit,
): DisplayList = DisplayListBuilder().apply(block).build(viewport, background)
