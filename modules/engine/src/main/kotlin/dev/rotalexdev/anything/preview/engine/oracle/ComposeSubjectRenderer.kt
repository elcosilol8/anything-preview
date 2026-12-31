package dev.rotalexdev.anything.preview.engine.oracle

import dev.rotalexdev.anything.preview.compose.ModifierSpec
import dev.rotalexdev.anything.preview.compose.PreviewResult
import dev.rotalexdev.anything.preview.compose.UiNode
import dev.rotalexdev.anything.preview.compose.composeSource
import dev.rotalexdev.anything.preview.engine.coverage.FidelityLevel
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Subject renderer over the repo's Compose evaluator.
 *
 * The compose package evaluates source into a [UiNode] tree but has no
 * measure/layout pass of its own, so this renderer carries a small
 * deterministic estimator: Column stacks vertically, Row horizontally, Box
 * overlays, Text measures with the same fixed glyph factor as the XML side,
 * and the layout-affecting modifiers (padding, fillMax*, size/width/height,
 * weight) are honored. Arrangement/alignment tokens, intrinsics, baseline
 * and draw modifiers are **not** modeled — declared here so nobody reads
 * L1-self numbers from this renderer as Compose fidelity. Its job in Ola A
 * is to give the differential framework a real subject and regression
 * signal; real layout fidelity is Ola C (modifier phases) measured against
 * Roborazzi.
 */
public class ComposeSubjectRenderer : OracleRenderer {
    override val rendererId: String = ID

    override val supportedLevels: Set<FidelityLevel> = setOf(
        FidelityLevel.L0_PARSE,
        FidelityLevel.L1_LAYOUT,
        FidelityLevel.L2_PAINT,
        FidelityLevel.L5_SEMANTICS,
    )

    override fun render(request: RenderRequest): RenderedFrame {
        require(request.kind == SourceKind.COMPOSE) {
            "ComposeSubjectRenderer renders Compose, got ${request.kind}"
        }
        val result = composeSource(request.source)
        val root = when (result) {
            is PreviewResult.Success -> result.root
            is PreviewResult.Failure -> return RenderedFrame.failure(
                rendererId,
                listOf(result.error.toString()) + result.diagnostics,
            )
        }
        val placed = place(
            node = root,
            xDp = 0.0,
            yDp = 0.0,
            availableWidthDp = request.widthDp,
            availableHeightDp = request.heightDp,
            path = "0",
        )
        val pixels = ArgbBuffer.solid(
            request.viewportWidthPx,
            request.viewportHeightPx,
            if (request.darkTheme) DARK_BACKGROUND else LIGHT_BACKGROUND,
        )
        rasterize(placed, pixels, request.density)
        return RenderedFrame(
            rendererId = rendererId,
            bounds = placed.toBounds(request.density),
            pixels = pixels,
            semantics = placed.toSemantics(request.density),
            diagnostics = result.diagnostics,
            succeeded = true,
        )
    }

    /** Placed compose node in dp space, before density scaling. */
    internal class Placed(
        val node: UiNode,
        val path: String,
        val xDp: Double,
        val yDp: Double,
        val widthDp: Double,
        val heightDp: Double,
        val children: List<Placed>,
    ) {
        fun rectPx(density: Double): IntRect = IntRect(
            (xDp * density).roundToInt(),
            (yDp * density).roundToInt(),
            ((xDp + widthDp) * density).roundToInt(),
            ((yDp + heightDp) * density).roundToInt(),
        )

        fun toBounds(density: Double): NodeBounds = NodeBounds(
            path = path,
            kind = node.kind,
            id = node.id,
            rect = rectPx(density),
            children = children.map { it.toBounds(density) },
        )

        fun toSemantics(density: Double): SemanticNode = SemanticNode(
            role = roleOf(node),
            label = labelOf(node),
            state = stateOf(node),
            actions = actionsOf(node),
            bounds = rectPx(density),
            children = children.map { it.toSemantics(density) },
        )
    }

    private fun place(
        node: UiNode,
        xDp: Double,
        yDp: Double,
        availableWidthDp: Double,
        availableHeightDp: Double,
        path: String,
    ): Placed {
        val padding = paddingOf(node)
        val forcedWidth = forcedWidthDp(node, availableWidthDp)
        val forcedHeight = forcedHeightDp(node, availableHeightDp)
        val innerWidth = ((forcedWidth ?: availableWidthDp) - padding.horizontal).coerceAtLeast(0.0)
        val innerHeight = ((forcedHeight ?: availableHeightDp) - padding.vertical).coerceAtLeast(0.0)
        val contentX = xDp + padding.start
        val contentY = yDp + padding.top
        val children = placeChildren(node, contentX, contentY, innerWidth, innerHeight, path)
        val contentWidth = children.maxOfOrNull { it.xDp + it.widthDp - contentX } ?: 0.0
        val contentHeight = children.maxOfOrNull { it.yDp + it.heightDp - contentY } ?: 0.0
        val intrinsic = intrinsicSizeDp(node, innerWidth)
        val width = (
            forcedWidth ?: minOf(
                availableWidthDp,
                maxOf(intrinsic.first, contentWidth + padding.horizontal),
            )
            ).coerceAtLeast(0.0)
        val height = (
            forcedHeight ?: minOf(
                availableHeightDp,
                maxOf(intrinsic.second, contentHeight + padding.vertical),
            )
            ).coerceAtLeast(0.0)
        return Placed(node, path, xDp, yDp, width, height, children)
    }

    private fun placeChildren(
        node: UiNode,
        contentX: Double,
        contentY: Double,
        innerWidth: Double,
        innerHeight: Double,
        path: String,
    ): List<Placed> = when (node) {
        is UiNode.Column, is UiNode.Fragment -> stackVertically(
            node,
            contentX,
            contentY,
            innerWidth,
            innerHeight,
            path,
        )
        is UiNode.Row -> stackHorizontally(node, contentX, contentY, innerWidth, innerHeight, path)
        else -> node.children.mapIndexed { index, child ->
            place(child, contentX, contentY, innerWidth, innerHeight, "$path/$index")
        }
    }

    private fun stackVertically(
        node: UiNode,
        contentX: Double,
        contentY: Double,
        innerWidth: Double,
        innerHeight: Double,
        path: String,
    ): List<Placed> {
        val placed = mutableListOf<Placed>()
        var cursorY = contentY
        val weighted = node.children.filter { weightOf(it) != null }
        val fixedHeight = node.children.filter { weightOf(it) == null }.sumOf {
            measureHeightDp(it, innerWidth, innerHeight)
        }
        val weightTotal = weighted.sumOf { weightOf(it) ?: 0.0 }
        val remaining = (innerHeight - fixedHeight).coerceAtLeast(0.0)
        node.children.forEachIndexed { index, child ->
            val weight = weightOf(child)
            val childHeight = if (weight != null && weightTotal > 0.0) {
                remaining * weight / weightTotal
            } else {
                measureHeightDp(child, innerWidth, innerHeight)
            }
            val childPlaced = place(child, contentX, cursorY, innerWidth, childHeight, "$path/$index")
            placed += childPlaced
            cursorY += childPlaced.heightDp
        }
        return placed
    }

    private fun stackHorizontally(
        node: UiNode,
        contentX: Double,
        contentY: Double,
        innerWidth: Double,
        innerHeight: Double,
        path: String,
    ): List<Placed> {
        val placed = mutableListOf<Placed>()
        var cursorX = contentX
        val weighted = node.children.filter { weightOf(it) != null }
        val fixedWidth = node.children.filter { weightOf(it) == null }.sumOf {
            measureWidthDp(it, innerWidth, innerHeight)
        }
        val weightTotal = weighted.sumOf { weightOf(it) ?: 0.0 }
        val remaining = (innerWidth - fixedWidth).coerceAtLeast(0.0)
        node.children.forEachIndexed { index, child ->
            val weight = weightOf(child)
            val childWidth = if (weight != null && weightTotal > 0.0) {
                remaining * weight / weightTotal
            } else {
                measureWidthDp(child, innerWidth, innerHeight)
            }
            val childPlaced = place(child, cursorX, contentY, childWidth, innerHeight, "$path/$index")
            placed += childPlaced
            cursorX += childPlaced.widthDp
        }
        return placed
    }

    private fun measureWidthDp(node: UiNode, availableWidth: Double, availableHeight: Double): Double =
        place(node, 0.0, 0.0, availableWidth, availableHeight, "measure").widthDp

    private fun measureHeightDp(node: UiNode, availableWidth: Double, availableHeight: Double): Double =
        place(node, 0.0, 0.0, availableWidth, availableHeight, "measure").heightDp

    private fun intrinsicSizeDp(node: UiNode, availableWidthDp: Double): Pair<Double, Double> = when (node) {
        is UiNode.Text -> textSizeDp(node, availableWidthDp)
        is UiNode.Button -> BUTTON_MIN_WIDTH_DP to BUTTON_MIN_HEIGHT_DP
        is UiNode.Spacer -> 0.0 to 0.0
        is UiNode.Divider -> availableWidthDp to (node.thickness?.value ?: 1.0)
        is UiNode.Generic -> GENERIC_DEFAULT_DP to GENERIC_DEFAULT_DP
        else -> 0.0 to 0.0
    }

    private fun textSizeDp(node: UiNode.Text, availableWidthDp: Double): Pair<Double, Double> {
        val fontSize = node.fontSize?.value ?: DEFAULT_FONT_SIZE_SP
        val charWidth = fontSize * CHAR_WIDTH_FACTOR
        val longestLine = node.text.split('\n').maxOfOrNull { it.length } ?: 0
        val naturalWidth = longestLine * charWidth
        val width = minOf(availableWidthDp.coerceAtLeast(0.0), naturalWidth)
        val charsPerLine = if (charWidth > 0) maxOf(1, (width / charWidth).toInt()) else 1
        var lines = node.text.split('\n').sumOf { line ->
            maxOf(1, ceil(line.length.toDouble() / charsPerLine).toInt())
        }
        node.maxLines?.let { lines = minOf(lines, it) }
        return width to lines * fontSize * LINE_HEIGHT_FACTOR
    }

    private data class PaddingDp(val start: Double, val top: Double, val end: Double, val bottom: Double) {
        val horizontal: Double get() = start + end
        val vertical: Double get() = top + bottom
    }

    private fun paddingOf(node: UiNode): PaddingDp {
        var result = PaddingDp(0.0, 0.0, 0.0, 0.0)
        for (modifier in node.modifiers) {
            if (modifier is ModifierSpec.Padding) {
                result = PaddingDp(
                    result.start + modifier.start.value,
                    result.top + modifier.top.value,
                    result.end + modifier.end.value,
                    result.bottom + modifier.bottom.value,
                )
            }
        }
        return result
    }

    private fun forcedWidthDp(node: UiNode, availableWidthDp: Double): Double? {
        var forced: Double? = null
        for (modifier in node.modifiers) {
            forced = when (modifier) {
                is ModifierSpec.FillMaxWidth -> availableWidthDp * modifier.fraction
                is ModifierSpec.FillMaxSize -> availableWidthDp * modifier.fraction
                is ModifierSpec.Width -> modifier.width.value
                is ModifierSpec.Size -> modifier.width.value
                is ModifierSpec.RequiredWidth -> modifier.width.value
                is ModifierSpec.RequiredSize -> modifier.width.value
                else -> forced
            }
        }
        return forced
    }

    private fun forcedHeightDp(node: UiNode, availableHeightDp: Double): Double? {
        var forced: Double? = null
        for (modifier in node.modifiers) {
            forced = when (modifier) {
                is ModifierSpec.FillMaxHeight -> availableHeightDp * modifier.fraction
                is ModifierSpec.FillMaxSize -> availableHeightDp * modifier.fraction
                is ModifierSpec.Height -> modifier.height.value
                is ModifierSpec.Size -> modifier.height.value
                is ModifierSpec.RequiredHeight -> modifier.height.value
                is ModifierSpec.RequiredSize -> modifier.height.value
                else -> forced
            }
        }
        return forced
    }

    private fun weightOf(node: UiNode): Double? =
        node.modifiers.filterIsInstance<ModifierSpec.Weight>().firstOrNull()?.weight

    private fun rasterize(placed: Placed, pixels: ArgbBuffer, density: Double) {
        val rect = placed.rectPx(density)
        for (modifier in placed.node.modifiers) {
            if (modifier is ModifierSpec.Background) {
                pixels.fillRect(rect, modifier.color.argb.toInt())
            }
            if (modifier is ModifierSpec.Border) {
                pixels.strokeRect(
                    rect,
                    modifier.color.argb.toInt(),
                    maxOf(1, (modifier.width.value * density).roundToInt()),
                )
            }
        }
        when (val node = placed.node) {
            is UiNode.Text -> drawTextBar(pixels, rect, node.text)
            is UiNode.Button -> pixels.strokeRect(rect, BUTTON_BORDER, maxOf(1, density.roundToInt()))
            is UiNode.Surface -> node.color?.let { pixels.fillRect(rect, it.argb.toInt()) }
            is UiNode.Card -> pixels.strokeRect(rect, CARD_BORDER, maxOf(1, density.roundToInt()))
            is UiNode.Divider -> pixels.fillRect(rect, node.color?.argb?.toInt() ?: DIVIDER_COLOR)
            else -> Unit
        }
        for (child in placed.children) rasterize(child, pixels, density)
    }

    private fun drawTextBar(pixels: ArgbBuffer, rect: IntRect, text: String) {
        if (text.isEmpty() || rect.isEmpty) return
        val barHeight = maxOf(1, rect.height / 2)
        val top = rect.top + (rect.height - barHeight) / 2
        pixels.fillRect(IntRect(rect.left, top, rect.right, top + barHeight), TEXT_BAR)
    }

    public companion object {
        public const val ID: String = "self-reference-compose"
        private const val LIGHT_BACKGROUND: Int = 0xFFFFFFFF.toInt()
        private const val DARK_BACKGROUND: Int = 0xFF121212.toInt()
        private const val TEXT_BAR: Int = 0xFF333333.toInt()
        private const val BUTTON_BORDER: Int = 0xFF6200EE.toInt()
        private const val CARD_BORDER: Int = 0xFFBDBDBD.toInt()
        private const val DIVIDER_COLOR: Int = 0xFFBDBDBD.toInt()
        private const val DEFAULT_FONT_SIZE_SP: Double = 14.0
        private const val CHAR_WIDTH_FACTOR: Double = 0.52
        private const val LINE_HEIGHT_FACTOR: Double = 1.25
        private const val BUTTON_MIN_WIDTH_DP: Double = 64.0
        private const val BUTTON_MIN_HEIGHT_DP: Double = 40.0
        private const val GENERIC_DEFAULT_DP: Double = 48.0
    }
}

internal fun roleOf(node: UiNode): String = when (node) {
    is UiNode.Text -> "text"
    is UiNode.Button -> "button"
    is UiNode.Generic -> when (node.name) {
        "Checkbox", "Switch", "RadioButton" -> "toggle"
        "Icon", "Image" -> "image"
        "TextField", "OutlinedTextField" -> "textField"
        "Slider" -> "slider"
        else -> if (node.children.isEmpty()) "leaf" else "container"
    }
    else -> if (node.children.isEmpty()) "leaf" else "container"
}

internal fun labelOf(node: UiNode): String? {
    for (modifier in node.modifiers) {
        if (modifier is ModifierSpec.Semantics) modifier.contentDescription?.let { return it }
        if (modifier is ModifierSpec.ClearAndSetSemantics) {
            modifier.contentDescription?.let { return it }
        }
    }
    return (node as? UiNode.Text)?.text?.ifEmpty { null }
}

internal fun stateOf(node: UiNode): Map<String, String> {
    val state = mutableMapOf<String, String>()
    if (node is UiNode.Button && !node.enabled) state["enabled"] = "false"
    for (modifier in node.modifiers) {
        when (modifier) {
            is ModifierSpec.Toggleable -> state["checked"] = modifier.value.toString()
            is ModifierSpec.Selectable -> state["selected"] = modifier.selected.toString()
            is ModifierSpec.Alpha -> if (modifier.alpha == 0.0) state["visible"] = "false"
            else -> Unit
        }
    }
    return state
}

internal fun actionsOf(node: UiNode): Set<String> {
    val actions = mutableSetOf<String>()
    if (node is UiNode.Button) actions += "click"
    for (modifier in node.modifiers) {
        when (modifier) {
            is ModifierSpec.Clickable, is ModifierSpec.CombinedClickable -> actions += "click"
            is ModifierSpec.Toggleable, is ModifierSpec.Selectable -> actions += "click"
            is ModifierSpec.Scroll -> actions += "scroll"
            else -> Unit
        }
    }
    return actions
}
