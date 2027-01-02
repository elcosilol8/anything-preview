package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * CSS background layers consumed at paint: the typed per-layer props
 * the HTML frontend emits (`backgroundImage`, `backgroundPosition`,
 * `backgroundSize`, `backgroundRepeat`, `backgroundOrigin`,
 * `backgroundClip`, `backgroundAttachment`, `backgroundBlendMode`)
 * resolve against the node's laid-out boxes into [PaintCommand.Gradient]
 * tiles under the background color, one clip per layer. List matching
 * follows CSS: every per-layer list cycles or truncates to the
 * `background-image` layer count, defaults are position `0% 0%`, size
 * `auto`, repeat `repeat`, origin `padding-box`, clip `border-box`,
 * attachment `scroll`, blend `normal`. A lone `backgroundGradientColors`
 * (+ `backgroundGradientAngleDeg`) with no `backgroundImage` paints as
 * one linear layer, for frontends that emit only the flat form.
 *
 * Declared limits, so nothing here fakes an effect:
 * - `url(…)` and the other image functions (`image-set`, `cross-fade`,
 *   `element`, `image`) are never fetched and paint nothing; the layer
 *   still counts for list matching, so sibling layers keep their own
 *   position/size/blend. No placeholder is substituted.
 * - Gradients have no intrinsic size or ratio, so `cover`/`contain`
 *   and an `auto` size component resolve to the positioning area, per
 *   spec. `background-size` percentages resolve against the
 *   positioning area; position percentages against area minus tile.
 * - `repeat` tiles fill the painting area (the clip box); `space`
 *   distributes whole tiles flush to its edges and `round` rescales
 *   the tile to a whole count across it — position is ignored on a
 *   `space`/`round` axis, as in CSS. Tiling is capped at
 *   [MAX_BACKGROUND_TILES] tiles per layer; a finer grid truncates
 *   instead of emitting an unbounded display list.
 * - `background-attachment: fixed` positions against the viewport
 *   (still clipped to the element's clip box); `local` positions
 *   against the content box shifted by the declared scroll offset, so
 *   the layer scrolls with the content; `scroll` is the origin box.
 * - `background-clip: text` masks the layer (and the background color,
 *   when the final clip value is `text`) to the subtree's text glyphs
 *   via [PaintCommand.Mask]; the text still paints over it with its
 *   declared color. Corner radii shrink by border/padding on the
 *   padding/content boxes (uniform approximation).
 * - A radial size keyword (`closest-side` and kin) arrives without
 *   the `circle`/`ellipse` it was declared with (the frontend keeps
 *   one shape enum), so it resolves as an ellipse; a lone
 *   `sizePercent` scales the default radii. Conic stop lengths are
 *   unreadable as turn fractions and distribute like missing
 *   positions. Stop positions outside 0–1 clamp to the tile edge.
 * - `background-blend-mode` blends each painted layer against the
 *   background stack beneath it inside an isolated group, never
 *   against the page backdrop.
 */

/** Most tiles one background layer may emit; finer repeat grids truncate. */
internal const val MAX_BACKGROUND_TILES: Int = 4096

/** Most stop copies a repeating gradient expands into. */
private const val MAX_REPEATING_STOPS: Int = 256

/** Which box a background layer positions against / clips to. */
internal enum class BackgroundBox { Border, Padding, Content, Text }

/** CSS `background-attachment` for one layer. */
internal enum class BackgroundAttachment { Scroll, Fixed, Local }

/** CSS `background-repeat` for one axis. */
internal enum class BackgroundRepeat { Repeat, NoRepeat, Space, Round }

/** One declared background layer, before geometry resolution. */
internal class BackgroundLayer(
    val image: BackgroundImage,
    val position: BackgroundPosition,
    val size: BackgroundSize,
    val repeatX: BackgroundRepeat,
    val repeatY: BackgroundRepeat,
    val origin: BackgroundBox,
    val clip: BackgroundBox,
    val attachment: BackgroundAttachment,
    val blendMode: BlendMode,
)

/** What one layer paints: a gradient, or a declared image that never loads. */
internal sealed interface BackgroundImage {
    /** `url(…)` / `image-set(…)` / …: declared, never fetched, paints nothing. */
    data object Unpainted : BackgroundImage

    /** A gradient function with its parsed prelude and stops. */
    class Gradient(
        val kind: GradientKind,
        val angleDeg: Double?,
        val shape: String?,
        val positionText: String?,
        val sizePercent: Double?,
        val stops: List<RawGradientStop>,
    ) : BackgroundImage
}

internal enum class GradientKind { Linear, Radial, Sweep, RepeatingLinear, RepeatingRadial, RepeatingSweep }

/** One stop as declared: color plus optional percent / dp / end-percent positions. */
internal class RawGradientStop(
    val color: Argb,
    val positionPercent: Double?,
    val positionDp: Double?,
    val positionEndPercent: Double?,
)

/** `background-position` for one layer: simple x/y, or the edge-offset form. */
internal sealed interface BackgroundPosition {
    /** x/y components: [PropValue.Num] is a percent, [PropValue.Dim] dp. */
    class Simple(val x: PropValue, val y: PropValue) : BackgroundPosition

    /** Edge keyword per axis with an optional offset component. */
    class Edge(val xEdge: String?, val xOffset: PropValue?, val yEdge: String?, val yOffset: PropValue?) :
        BackgroundPosition
}

/** `background-size` for one layer. */
internal sealed interface BackgroundSize {
    /** `cover`/`contain`/`auto`: a gradient fills the positioning area. */
    data object FillArea : BackgroundSize

    /** Width/height components: Dim dp, Dim fraction of the area, or `Auto`. */
    class Components(val width: PropValue, val height: PropValue) : BackgroundSize
}

/**
 * The node's background stack resolved for paint, or null when it
 * declares no layers and no `background-clip` (the historical
 * single-color path then paints exactly what it always did).
 */
internal class NodeBackground(
    /** Layers in declared order: first is topmost, as in CSS. */
    val layers: List<BackgroundLayer>,
    /** Clip box for the background color: the final layer's clip value. */
    val colorClip: BackgroundBox,
) {
    /** True when some layer (or the color) clips to the foreground text. */
    val clipText: Boolean get() = colorClip == BackgroundBox.Text || layers.any { it.clip == BackgroundBox.Text }

    /** True when a painted layer blends against the stack beneath it. */
    val blends: Boolean
        get() = layers.any { it.blendMode != BlendMode.Normal && it.image is BackgroundImage.Gradient }

    /** True when at least one layer actually paints (a gradient). */
    val paintsLayer: Boolean get() = layers.any { it.image is BackgroundImage.Gradient }
}

/** Reads the typed background props of this node into a [NodeBackground]. */
internal fun UiNode.nodeBackground(): NodeBackground? {
    val images = backgroundImages()
    val clips = enumListProp("backgroundClip").map { backgroundBox(it) }
    if (images.isEmpty() && clips.isEmpty()) return null
    val positions = listProp("backgroundPosition")
    val sizes = listProp("backgroundSize")
    val repeats = listProp("backgroundRepeat")
    val origins = enumListProp("backgroundOrigin")
    val attachments = enumListProp("backgroundAttachment")
    val blends = enumListProp("backgroundBlendMode")
    val layers = images.mapIndexed { index, image ->
        val repeat = repeats.cycled(index) as? PropValue.MapVal
        BackgroundLayer(
            image = image,
            position = backgroundPosition(positions.cycled(index)),
            size = backgroundSize(sizes.cycled(index)),
            repeatX = backgroundRepeat(repeat?.entries?.get("x")),
            repeatY = backgroundRepeat(repeat?.entries?.get("y")),
            origin = backgroundBox(origins.cycled(index) ?: "paddingbox"),
            clip = clips.cycled(index) ?: BackgroundBox.Border,
            attachment = backgroundAttachment(attachments.cycled(index)),
            blendMode = blendModeNamed(blends.cycled(index)),
        )
    }
    // The color clips by the final (bottom) layer's clip value after
    // list cycling; with no layers, by the last declared clip value.
    val colorClip = layers.lastOrNull()?.clip ?: clips.lastOrNull() ?: BackgroundBox.Border
    return NodeBackground(layers, colorClip)
}

/** The declared image layers, topmost first; empty for `none`/undeclared. */
private fun UiNode.backgroundImages(): List<BackgroundImage> {
    when (val value = props["backgroundImage"]) {
        is PropValue.ListVal -> return value.items.map { backgroundImage(it) }
        is PropValue.EnumVal -> return emptyList()
        else -> Unit
    }
    // Flat fallback for frontends without layered props: one linear layer.
    val colors = (props["backgroundGradientColors"] as? PropValue.ListVal)?.items
        ?.mapNotNull { (it as? PropValue.Color)?.toArgb() }
        .orEmpty()
    if (colors.isEmpty()) return emptyList()
    val angle = (props["backgroundGradientAngleDeg"] as? PropValue.Num)?.value
    return listOf(
        BackgroundImage.Gradient(
            kind = GradientKind.Linear,
            angleDeg = angle,
            shape = null,
            positionText = null,
            sizePercent = null,
            stops = colors.map { RawGradientStop(it, null, null, null) },
        ),
    )
}

/** One typed image layer map as a [BackgroundImage]; shared with border-image sources. */
internal fun backgroundImage(value: PropValue): BackgroundImage {
    val entries = (value as? PropValue.MapVal)?.entries ?: return BackgroundImage.Unpainted
    val kind = when (enumName(entries["kind"])) {
        "lineargradient" -> GradientKind.Linear
        "radialgradient" -> GradientKind.Radial
        "conicgradient" -> GradientKind.Sweep
        "repeatinglineargradient" -> GradientKind.RepeatingLinear
        "repeatingradialgradient" -> GradientKind.RepeatingRadial
        "repeatingconicgradient" -> GradientKind.RepeatingSweep
        else -> return BackgroundImage.Unpainted
    }
    val stops = (entries["stops"] as? PropValue.ListVal)?.items.orEmpty().mapNotNull { rawGradientStop(it) }
    if (stops.isEmpty()) return BackgroundImage.Unpainted
    return BackgroundImage.Gradient(
        kind = kind,
        angleDeg = (entries["angleDeg"] as? PropValue.Num)?.value,
        shape = enumName(entries["shape"]),
        positionText = (entries["position"] as? PropValue.Str)?.value,
        sizePercent = (entries["sizePercent"] as? PropValue.Num)?.value,
        stops = stops,
    )
}

private fun rawGradientStop(value: PropValue): RawGradientStop? {
    val entries = (value as? PropValue.MapVal)?.entries ?: return null
    val color = (entries["color"] as? PropValue.Color)?.toArgb() ?: return null
    return RawGradientStop(
        color = color,
        positionPercent = (entries["positionPercent"] as? PropValue.Num)?.value,
        positionDp = (entries["position"] as? PropValue.Dim)?.toDp(),
        positionEndPercent = (entries["positionEndPercent"] as? PropValue.Num)?.value,
    )
}

private fun backgroundPosition(value: PropValue?): BackgroundPosition {
    val entries = (value as? PropValue.MapVal)?.entries
        ?: return BackgroundPosition.Simple(PropValue.Num(0.0), PropValue.Num(0.0))
    val xEdge = enumName(entries["xEdge"])
    val yEdge = enumName(entries["yEdge"])
    if (xEdge != null || yEdge != null) {
        return BackgroundPosition.Edge(xEdge, entries["xOffset"], yEdge, entries["yOffset"])
    }
    return BackgroundPosition.Simple(
        entries["x"] ?: PropValue.Num(0.0),
        entries["y"] ?: PropValue.Num(0.0),
    )
}

private fun backgroundSize(value: PropValue?): BackgroundSize {
    val entries = (value as? PropValue.MapVal)?.entries ?: return BackgroundSize.FillArea
    val width = entries["width"] ?: return BackgroundSize.FillArea
    val height = entries["height"] ?: PropValue.EnumVal("BackgroundSize", "Auto")
    return BackgroundSize.Components(width, height)
}

private fun backgroundRepeat(value: PropValue?): BackgroundRepeat = when (enumName(value)) {
    "norepeat" -> BackgroundRepeat.NoRepeat
    "space" -> BackgroundRepeat.Space
    "round" -> BackgroundRepeat.Round
    else -> BackgroundRepeat.Repeat
}

private fun backgroundBox(name: String?): BackgroundBox = when (name) {
    "paddingbox" -> BackgroundBox.Padding
    "contentbox" -> BackgroundBox.Content
    "text" -> BackgroundBox.Text
    else -> BackgroundBox.Border
}

private fun backgroundAttachment(name: String?): BackgroundAttachment = when (name) {
    "fixed" -> BackgroundAttachment.Fixed
    "local" -> BackgroundAttachment.Local
    else -> BackgroundAttachment.Scroll
}

/** Enum constant name normalized like [propEnum]: lowercase, alphanumerics only. */
private fun enumName(value: PropValue?): String? =
    (value as? PropValue.EnumVal)?.name?.lowercase()?.filter { it.isLetterOrDigit() }

private fun UiNode.listProp(key: String): List<PropValue> = (props[key] as? PropValue.ListVal)?.items.orEmpty()

private fun UiNode.enumListProp(key: String): List<String?> = listProp(key).map { enumName(it) }

/** CSS list matching: [index] cycles through the list; empty means undeclared. */
private fun <T> List<T>.cycled(index: Int): T? = if (isEmpty()) null else this[index % size]

/** The node's border/padding/content boxes and their corner radii. */
private class BackgroundBoxes(
    private val bounds: Bounds,
    private val corner: Double,
    borderWidth: Double,
    private val padding: Insets,
    private val cornerRadii: CornerRadii = CornerRadii.uniform(corner),
) {
    private val paddingBox: Bounds = bounds.insetBy(Insets.all(borderWidth))
    private val contentBox: Bounds = paddingBox.insetBy(padding)
    private val paddingRadius: Double = max(0.0, corner - borderWidth)
    private val contentRadius: Double =
        max(0.0, paddingRadius - max(max(padding.left, padding.right), max(padding.top, padding.bottom)))
    private val paddingRadii: CornerRadii = cornerRadii.shrunkBy(borderWidth)
    private val contentRadii: CornerRadii = paddingRadii.shrunkBy(
        max(max(padding.left, padding.right), max(padding.top, padding.bottom)),
    )

    /** [kind]'s box; `text` paints over the border box and masks to glyphs. */
    fun box(kind: BackgroundBox): Bounds = when (kind) {
        BackgroundBox.Border, BackgroundBox.Text -> bounds
        BackgroundBox.Padding -> paddingBox
        BackgroundBox.Content -> contentBox
    }

    fun radius(kind: BackgroundBox): Double = when (kind) {
        BackgroundBox.Border, BackgroundBox.Text -> corner
        BackgroundBox.Padding -> paddingRadius
        BackgroundBox.Content -> contentRadius
    }

    fun radii(kind: BackgroundBox): CornerRadii = when (kind) {
        BackgroundBox.Border, BackgroundBox.Text -> cornerRadii
        BackgroundBox.Padding -> paddingRadii
        BackgroundBox.Content -> contentRadii
    }

    fun clipShape(kind: BackgroundBox): ClipShape = ClipShape.RoundedRect(box(kind), radii(kind))
}

/**
 * Paints the background color (when [color] is set) and every layer
 * over it, bottom layer first, each clipped to its clip box — or
 * masked to [mask] glyphs for `background-clip: text`. A blending
 * layer wraps the whole stack in an isolated group so
 * `background-blend-mode` composites inside the element only.
 */
internal fun DisplayListBuilder.paintBackgroundStack(
    node: UiNode,
    bounds: Bounds,
    corner: Double,
    color: Argb?,
    background: NodeBackground,
    viewport: Bounds,
    scrollLeft: Double,
    scrollTop: Double,
    mask: List<PaintCommand>,
) {
    val boxes = BackgroundBoxes(
        bounds,
        corner,
        node.style.border?.width ?: 0.0,
        node.paddingInsets,
        node.cornerRadii(corner),
    )
    // Stack parts in paint order, each flagged when it clips to text;
    // consecutive text-clipped parts share one Mask (one saveLayer on
    // a surface) instead of masking color and layers separately.
    val parts = mutableListOf<Pair<Boolean, List<PaintCommand>>>()
    if (color != null) {
        val part = DisplayListBuilder()
        part.paintBackgroundClipped(background.colorClip, boxes, node.id) {
            roundRect(
                boxes.box(background.colorClip),
                radii = boxes.radii(background.colorClip),
                fill = color,
                nodeId = node.id,
            )
        }
        parts += (background.colorClip == BackgroundBox.Text) to part.build()
    }
    for (layer in background.layers.asReversed()) {
        val part = DisplayListBuilder()
        part.paintBackgroundLayer(layer, node, boxes, viewport, scrollLeft, scrollTop)
        val commands = part.build()
        if (commands.isNotEmpty()) parts += (layer.clip == BackgroundBox.Text) to commands
    }
    val stack: DisplayListBuilder.() -> Unit = {
        var index = 0
        while (index < parts.size) {
            val masked = parts[index].first
            val segment = mutableListOf<PaintCommand>()
            while (index < parts.size && parts[index].first == masked) {
                segment += parts[index].second
                index++
            }
            if (masked) {
                if (mask.isNotEmpty()) add(PaintCommand.Mask(mask, segment, node.id))
            } else {
                addAll(segment)
            }
        }
    }
    if (background.blends) {
        group(isolation = Isolation.Isolate, nodeId = node.id, block = stack)
    } else {
        stack()
    }
}

/**
 * [block] clipped to [clip]'s box; for `text` the border box clips
 * here and the caller masks the finished part to the text glyphs.
 */
private fun DisplayListBuilder.paintBackgroundClipped(
    clip: BackgroundBox,
    boxes: BackgroundBoxes,
    nodeId: String?,
    block: DisplayListBuilder.() -> Unit,
) {
    clip(boxes.clipShape(clip), nodeId = nodeId, block = block)
}

private fun DisplayListBuilder.paintBackgroundLayer(
    layer: BackgroundLayer,
    node: UiNode,
    boxes: BackgroundBoxes,
    viewport: Bounds,
    scrollLeft: Double,
    scrollTop: Double,
) {
    val image = layer.image as? BackgroundImage.Gradient ?: return
    val area = positioningArea(layer, boxes, viewport, scrollLeft, scrollTop)
    val clipBox = boxes.box(layer.clip)
    if (area.width <= 0.0 || area.height <= 0.0 || clipBox.width <= 0.0 || clipBox.height <= 0.0) return
    val tileWidth = tileExtent(layer.size, horizontal = true, area = area)
    val tileHeight = tileExtent(layer.size, horizontal = false, area = area)
    if (tileWidth <= 0.0 || tileHeight <= 0.0) return
    val firstX = area.x + positionOffset(layer.position, horizontal = true, area = area, tile = tileWidth)
    val firstY = area.y + positionOffset(layer.position, horizontal = false, area = area, tile = tileHeight)
    val (startsX, effectiveWidth) = tileStarts(layer.repeatX, clipBox.x, clipBox.width, firstX, tileWidth)
    val (startsY, effectiveHeight) = tileStarts(layer.repeatY, clipBox.y, clipBox.height, firstY, tileHeight)
    paintBackgroundClipped(layer.clip, boxes, node.id) {
        var painted = 0
        for (startY in startsY) {
            for (startX in startsX) {
                if (painted >= MAX_BACKGROUND_TILES) return@paintBackgroundClipped
                val tile = Bounds(startX, startY, effectiveWidth, effectiveHeight)
                gradient(tile, resolveGradient(image, tile), layer.blendMode, node.id)
                painted++
            }
        }
    }
}

/** Where a layer positions: origin box, viewport for `fixed`, scrolled content box for `local`. */
private fun positioningArea(
    layer: BackgroundLayer,
    boxes: BackgroundBoxes,
    viewport: Bounds,
    scrollLeft: Double,
    scrollTop: Double,
): Bounds = when (layer.attachment) {
    BackgroundAttachment.Fixed -> viewport
    BackgroundAttachment.Local -> boxes.box(BackgroundBox.Content).translated(-scrollLeft, -scrollTop)
    BackgroundAttachment.Scroll -> boxes.box(layer.origin)
}

/** Tile extent on one axis: `auto`/`cover`/`contain` fill the area (no intrinsic size). */
private fun tileExtent(size: BackgroundSize, horizontal: Boolean, area: Bounds): Double {
    val extent = if (horizontal) area.width else area.height
    val component = when (size) {
        BackgroundSize.FillArea -> return extent
        is BackgroundSize.Components -> if (horizontal) size.width else size.height
    }
    return when (component) {
        is PropValue.Dim ->
            if (component.unit == DimUnit.FRACTION) component.value * extent else component.toDp() ?: extent
        is PropValue.Num -> component.value
        else -> extent
    }
}

/** First tile offset from the positioning area's start edge on one axis. */
private fun positionOffset(position: BackgroundPosition, horizontal: Boolean, area: Bounds, tile: Double): Double {
    val extent = if (horizontal) area.width else area.height
    return when (position) {
        is BackgroundPosition.Simple ->
            simpleOffset(if (horizontal) position.x else position.y, extent, tile)
        is BackgroundPosition.Edge -> {
            val edge = if (horizontal) position.xEdge else position.yEdge
            val offset = if (horizontal) position.xOffset else position.yOffset
            when (edge) {
                "left", "top" -> edgeOffset(offset, extent)
                "right", "bottom" -> extent - tile - edgeOffset(offset, extent)
                else -> (extent - tile) / 2.0
            }
        }
    }
}

/** Simple-form component: percent of (area − tile), or a dp length. */
private fun simpleOffset(component: PropValue, extent: Double, tile: Double): Double = when (component) {
    is PropValue.Num -> (extent - tile) * component.value / 100.0
    is PropValue.Dim -> component.toDp() ?: 0.0
    else -> 0.0
}

/** Edge-offset component: percent of the positioning area, or a dp length. */
private fun edgeOffset(component: PropValue?, extent: Double): Double = when (component) {
    is PropValue.Num -> extent * component.value / 100.0
    is PropValue.Dim -> component.toDp() ?: 0.0
    else -> 0.0
}

/**
 * Tile start coordinates on one axis plus the effective tile extent
 * (`round` rescales it). Repeat grids cover the painting area
 * ([clipStart]..[clipStart]+[clipSize]) phased from [first].
 */
private fun tileStarts(
    mode: BackgroundRepeat,
    clipStart: Double,
    clipSize: Double,
    first: Double,
    tile: Double,
): Pair<List<Double>, Double> = when (mode) {
    BackgroundRepeat.NoRepeat -> listOf(first) to tile
    BackgroundRepeat.Repeat -> {
        val firstIndex = floor((clipStart - tile - first) / tile).toInt() + 1
        val lastIndex = ceil((clipStart + clipSize - first) / tile).toInt() - 1
        val count = (lastIndex - firstIndex + 1).coerceIn(0, MAX_BACKGROUND_TILES)
        List(count) { first + (firstIndex + it) * tile } to tile
    }
    BackgroundRepeat.Space -> {
        val count = floor(clipSize / tile).toInt().coerceAtMost(MAX_BACKGROUND_TILES)
        if (count < 2) {
            listOf(first) to tile
        } else {
            val spacing = (clipSize - count * tile) / (count - 1)
            List(count) { clipStart + it * (tile + spacing) } to tile
        }
    }
    BackgroundRepeat.Round -> {
        val count = max(1, (clipSize / tile).roundToInt()).coerceAtMost(MAX_BACKGROUND_TILES)
        val effective = clipSize / count
        List(count) { clipStart + it * effective } to effective
    }
}

/** One gradient image resolved to dp geometry inside its [tile]; shared with border-image paint. */
internal fun resolveGradient(image: BackgroundImage.Gradient, tile: Bounds): GradientPaint = when (image.kind) {
    GradientKind.Linear, GradientKind.RepeatingLinear -> {
        val radians = Math.toRadians(image.angleDeg ?: 180.0)
        val directionX = sin(radians)
        val directionY = -cos(radians)
        val length = abs(tile.width * directionX) + abs(tile.height * directionY)
        val center = Point(tile.centerX, tile.centerY)
        GradientPaint.Linear(
            start = Point(center.x - directionX * length / 2.0, center.y - directionY * length / 2.0),
            end = Point(center.x + directionX * length / 2.0, center.y + directionY * length / 2.0),
            stops = gradientStops(image, length),
        )
    }
    GradientKind.Radial, GradientKind.RepeatingRadial -> {
        val center = gradientCenter(image.positionText, tile)
        val (radiusX, radiusY) = radialRadii(image, tile, center)
        GradientPaint.Radial(center, radiusX, radiusY, gradientStops(image, radiusX))
    }
    GradientKind.Sweep, GradientKind.RepeatingSweep -> GradientPaint.Sweep(
        center = gradientCenter(image.positionText, tile),
        startAngleDeg = image.angleDeg ?: 0.0,
        stops = gradientStops(image, lengthDp = null),
    )
}

/** Radial/conic center from the declared `at …` position text; center by default. */
private fun gradientCenter(text: String?, tile: Bounds): Point {
    var x: Double? = null
    var y: Double? = null
    for (token in text?.split(Regex("\\s+")).orEmpty()) {
        when {
            token == "left" -> x = tile.x
            token == "right" -> x = tile.right
            token == "top" -> y = tile.y
            token == "bottom" -> y = tile.bottom
            token == "center" -> if (x == null) {
                x = tile.centerX
            } else if (y == null) {
                y = tile.centerY
            }
            token.endsWith("%") -> {
                val percent = token.dropLast(1).toDoubleOrNull() ?: continue
                if (x == null) x = tile.x + tile.width * percent / 100.0 else y = tile.y + tile.height * percent / 100.0
            }
        }
    }
    return Point(x ?: tile.centerX, y ?: tile.centerY)
}

/** Radial radii for the declared shape/size against [tile] around [center]. */
private fun radialRadii(image: BackgroundImage.Gradient, tile: Bounds, center: Point): Pair<Double, Double> {
    val nearX = min(center.x - tile.x, tile.right - center.x)
    val nearY = min(center.y - tile.y, tile.bottom - center.y)
    val farX = max(center.x - tile.x, tile.right - center.x)
    val farY = max(center.y - tile.y, tile.bottom - center.y)
    var radii = when (image.shape) {
        "circle" -> {
            val radius = sqrt(farX * farX + farY * farY)
            radius to radius
        }
        "closestside" -> nearX to nearY
        "farthestside" -> farX to farY
        "closestcorner" -> nearX * sqrt(2.0) to nearY * sqrt(2.0)
        else -> farX * sqrt(2.0) to farY * sqrt(2.0)
    }
    image.sizePercent?.let { percent ->
        radii = radii.first * percent / 100.0 to radii.second * percent / 100.0
    }
    return max(0.0, radii.first) to max(0.0, radii.second)
}

/**
 * Declared stops resolved to brush-ready [GradientStop]s: double
 * positions expand to hard-stop pairs, dp positions divide by
 * [lengthDp] (the gradient line length / horizontal radius; null for
 * conic, where a length is not a turn fraction), missing positions
 * distribute per the CSS fixup, positions clamp monotonic and into
 * 0.0–1.0, and a repeating gradient tiles its period across the
 * whole range.
 */
private fun gradientStops(image: BackgroundImage.Gradient, lengthDp: Double?): List<GradientStop> {
    val expanded = mutableListOf<Pair<Argb, Double?>>()
    for (stop in image.stops) {
        expanded += stop.color to stopFraction(stop, lengthDp)
        stop.positionEndPercent?.let { expanded += stop.color to it / 100.0 }
    }
    val positions = fixupStopPositions(expanded.map { it.second })
    var stops = expanded.mapIndexed { index, (color, _) -> color to positions[index] }
    val repeating = image.kind == GradientKind.RepeatingLinear ||
        image.kind == GradientKind.RepeatingRadial ||
        image.kind == GradientKind.RepeatingSweep
    if (repeating) stops = expandRepeatingStops(stops)
    val clamped = stops.map { (color, position) -> GradientStop(color, position.coerceIn(0.0, 1.0)) }
    return when {
        clamped.size >= 2 -> clamped
        clamped.single().position < 1.0 -> clamped + clamped.single().copy(position = 1.0)
        else -> listOf(clamped.single().copy(position = 0.0)) + clamped
    }
}

private fun stopFraction(stop: RawGradientStop, lengthDp: Double?): Double? = when {
    stop.positionPercent != null -> stop.positionPercent / 100.0
    stop.positionDp != null && lengthDp != null && lengthDp > 0.0 -> stop.positionDp / lengthDp
    else -> null
}

/** CSS stop fixup: first/last default to 0/1, gaps distribute, then monotonic. */
private fun fixupStopPositions(declared: List<Double?>): List<Double> {
    val positions = declared.toMutableList()
    if (positions.first() == null) positions[0] = 0.0
    if (positions.last() == null) positions[positions.lastIndex] = 1.0
    var index = 0
    while (index < positions.size) {
        if (positions[index] != null) {
            index++
            continue
        }
        var end = index
        while (positions[end] == null) end++
        val from = positions[index - 1]!!
        val to = positions[end]!!
        for (gap in index until end) {
            positions[gap] = from + (to - from) * (gap - index + 1) / (end - index + 1)
        }
        index = end
    }
    val resolved = positions.map { it!! }.toMutableList()
    for (i in 1 until resolved.size) {
        if (resolved[i] < resolved[i - 1]) resolved[i] = resolved[i - 1]
    }
    return resolved
}

/** Tiles a repeating gradient's period (its last stop) across 0.0–1.0. */
private fun expandRepeatingStops(stops: List<Pair<Argb, Double>>): List<Pair<Argb, Double>> {
    val period = stops.last().second
    if (period <= 0.0 || period >= 1.0) return stops
    val expanded = mutableListOf<Pair<Argb, Double>>()
    var offset = 0.0
    while (offset < 1.0 && expanded.size < MAX_REPEATING_STOPS) {
        for ((color, position) in stops) {
            if (expanded.size >= MAX_REPEATING_STOPS) break
            expanded += color to offset + position
        }
        offset += period
    }
    return expanded
}

/**
 * The node's chrome — elevation shadow, background color and layers,
 * border (or border image, which replaces it) — then [paintContent] (kind painter and children), in CSS
 * paint order. Shared by [Renderer] and the incremental renderer so
 * both emit the same background stack; [paintShadow] is the fast
 * mode's declared shadow approximation and [background] the node's
 * resolved layers (null for the historical single-color path).
 *
 * `background-clip: text` needs the subtree's text before the
 * background can mask to it, so only then is [paintContent] collected
 * first and emitted after the stack; every other node paints in the
 * historical order with identical commands.
 */
internal fun DisplayListBuilder.paintChromeWithBackground(
    placed: PlacedNode,
    corner: Double,
    color: Argb?,
    background: NodeBackground?,
    viewport: Bounds,
    density: Float,
    fontScale: Float,
    paintShadow: Boolean,
    paintContent: DisplayListBuilder.() -> Unit,
) {
    val node = placed.node
    val bounds = placed.bounds
    val content: List<PaintCommand>? = if (background?.clipText == true) {
        DisplayListBuilder().apply(paintContent).build()
    } else {
        null
    }
    // Declared box shadows paint exactly (offset/spread/color/inset);
    // the elevation rect is only the fallback for nodes whose shadow
    // is an elevation, not a CSS declaration the frontend seeded it
    // from (that would double-paint the same shadow).
    val declaredShadow = paintShadow && paintOuterBoxShadows(node, bounds, corner)
    val elevation = node.style.elevation ?: 0.0
    if (paintShadow && !declaredShadow && elevation > 0.0 && bounds.width > 0.0 && bounds.height > 0.0) {
        roundRect(
            bounds = bounds.translated(0.0, elevation / 2),
            radius = corner,
            fill = Argb.BLACK.multipliedAlpha(min(0.35, 0.08 + elevation * 0.02)),
            nodeId = node.id,
        )
    }
    if (background == null) {
        if (color != null) roundRect(bounds, radii = node.cornerRadii(corner), fill = color, nodeId = node.id)
    } else {
        val scroll = placed.scrollInfo(density, fontScale)
        paintBackgroundStack(
            node = node,
            bounds = bounds,
            corner = corner,
            color = color,
            background = background,
            viewport = viewport,
            scrollLeft = scroll?.scrollLeft ?: 0.0,
            scrollTop = scroll?.scrollTop ?: 0.0,
            mask = content?.let { textMaskCommands(it) }.orEmpty(),
        )
    }
    if (paintShadow) paintInsetBoxShadows(node, bounds, corner)
    // A declared border-image source replaces the normal border
    // paint (url() sources paint nothing); see BorderImage.kt.
    val borderImage = node.nodeBorderImage()
    if (borderImage != null) {
        paintBorderImage(node, bounds, borderImage, density, fontScale)
    } else {
        paintBorder(node, bounds, corner)
    }
    paintOutline(node, bounds, corner)
    paintColumnRule(placed)
    if (content != null) addAll(content) else paintContent()
}

/**
 * The text commands of [commands] as a `background-clip: text` mask:
 * glyph coverage only, so text color forces opaque black and group
 * alpha/blend normalize away (element opacity applies outside the
 * mask, through the node's own group). Wrappers (clip, transform)
 * stay, so transformed or scrolled text masks where it paints.
 * Placeholder labels for unknown kinds are text commands too and mask
 * like real text — declared, since the display list cannot tell them
 * apart from a label the author wrote.
 */
private fun textMaskCommands(commands: List<PaintCommand>): List<PaintCommand> = commands.flatMap { command ->
    when (command) {
        is PaintCommand.Text -> listOf(command.copy(paint = command.paint.copy(color = Argb.BLACK)))
        is PaintCommand.Clip -> textMaskCommands(command.commands)
            .takeIf { it.isNotEmpty() }
            ?.let { listOf(command.copy(commands = it)) }
            .orEmpty()
        is PaintCommand.Transform -> textMaskCommands(command.commands)
            .takeIf { it.isNotEmpty() }
            ?.let { listOf(command.copy(commands = it)) }
            .orEmpty()
        is PaintCommand.Group -> textMaskCommands(command.commands)
            .takeIf { it.isNotEmpty() }
            ?.let {
                listOf(
                    command.copy(
                        commands = it,
                        alpha = 1.0,
                        blendMode = BlendMode.Normal,
                        isolation = Isolation.Auto,
                    ),
                )
            }
            .orEmpty()
        is PaintCommand.Mask -> textMaskCommands(command.commands)
        else -> emptyList()
    }
}

/**
 * CSS `mask-image` gradient layers as mask commands over the border
 * box: the gradient alpha is the mask, so `linear-gradient(black,
 * transparent)` fades the element out exactly as declared. `url()`
 * layers are never fetched and contribute no mask (declared);
 * mask-size/position/repeat are outside the denominator and read as
 * the initial border-box tile.
 */
internal fun UiNode.maskGradientCommands(bounds: Bounds): List<PaintCommand> {
    val items = (props["maskImage"] as? PropValue.ListVal)?.items ?: return emptyList()
    return items.mapNotNull { item ->
        val image = backgroundImage(item) as? BackgroundImage.Gradient ?: return@mapNotNull null
        PaintCommand.Gradient(bounds, resolveGradient(image, bounds), BlendMode.Normal, id)
    }
}
